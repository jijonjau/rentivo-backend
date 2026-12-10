package com.rentivo.rental_saas.service;

import com.rentivo.rental_saas.common.exception.*;
import com.rentivo.rental_saas.common.messaging.event.OtpEventType;
import com.rentivo.rental_saas.common.messaging.event.OtpRequestedEvent;
import com.rentivo.rental_saas.common.messaging.publisher.RabbitMQPublisher;
import com.rentivo.rental_saas.dto.AuthResponse;
import com.rentivo.rental_saas.dto.LoginRequest;
import com.rentivo.rental_saas.dto.RegisterUserRequest;
import com.rentivo.rental_saas.entity.PasswordHistory;
import com.rentivo.rental_saas.entity.Roles;
import com.rentivo.rental_saas.entity.Users;
import com.rentivo.rental_saas.repository.PasswordHistoryRepo;
import com.rentivo.rental_saas.repository.RolesRepo;
import com.rentivo.rental_saas.repository.UserRepo;
import com.rentivo.rental_saas.security.JwtService;
import com.rentivo.rental_saas.utils.AccountType;
import com.rentivo.rental_saas.utils.EntityStatus;
import com.rentivo.rental_saas.utils.OnboardingStatus;
import lombok.RequiredArgsConstructor;
import org.apache.coyote.BadRequestException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class AuthService {
    private final UserRepo userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final RolesRepo roleRepo;
    private final RabbitMQPublisher rabbitMQPublisher;
    private final PasswordHistoryRepo passwordHistoryRepo;
    private final RefreshTokenService refreshTokenService;

    @Value("${app.terms.version}")
    private String termsVersion;


    public AuthResponse login(LoginRequest loginRequest) {

        Users user = userRepository.findByEmail(loginRequest.getEmail())
                .orElseThrow(() ->
                        new InvalidCredentialsException("Invalid email or password")
                );

        if (!passwordEncoder.matches(
                loginRequest.getPassword(), user.getPasswordHash())) {
            throw new InvalidCredentialsException("Invalid email or password");
        }

        // Reject disabled accounts
        if (user.getStatus() == EntityStatus.DISABLED) {
            throw new AccountDisabledException("Account is unavailable");
        }

        // Only allow active accounts or pending, unverified accounts
        if (user.getStatus() != EntityStatus.ACTIVE
                && !(user.getStatus() == EntityStatus.PENDING && !user.isVerified())) {
            throw new AccountDisabledException("Account is unavailable");
        }

        rabbitMQPublisher.publish(
                "login.otp",
                new OtpRequestedEvent(
                        user.getId(),
                        user.getEmail(),
                        OtpEventType.LOGIN
                )
        );

        AuthResponse response = new AuthResponse();
        response.setOtpToken(
                jwtService.generateOtpToken(user.getId(), "LOGIN_OTP")
        );
        response.setExpiresIn(jwtService.getOtpTokenExpirationTime());

        return response;
    }

    public AuthResponse registerUser(RegisterUserRequest createUserRequest) {
        AccountType accountType =
                AccountType.fromCode(createUserRequest.getAccountType());

        if (userRepository.existsByEmail(createUserRequest.getEmail())) {
            throw new ResourceAlreadyExistsException("Email already exists");
        }

        String roleName = switch (accountType) {
            case TENANT -> "TENANT";
            case LANDLORD -> "LANDLORD";
            case AGENCY -> "AGENCY_ADMIN";
            case PLATFORM -> throw new IllegalArgumentException(
                    "Invalid account type"
            );
        };

        Roles role = roleRepo
                .findByRoleNameAndAccountTypeAndSystemRole(
                        roleName,
                        accountType,
                        true
                )
                .orElseThrow(() ->
                        new ResourceNotFoundException("Role not found")
                );

        Users user = new Users();
        user.setFirstName(createUserRequest.getFirstName());
        user.setLastName(createUserRequest.getLastName());
        user.setEmail(createUserRequest.getEmail());
        user.setPhoneNumber(createUserRequest.getPhoneNumber());
        user.setAccountType(accountType);
        user.setRole(role);
        user.setPasswordHash(passwordEncoder.encode(createUserRequest.getPassword()));
        user.setVerified(false);
        user.setAcceptTerms(createUserRequest.isAcceptTerms());
        user.setStatus(EntityStatus.DISABLED);
        user.setOnboardingStatus(OnboardingStatus.PENDING_VERIFICATION);
        if (createUserRequest.isAcceptTerms()) {
            user.setAcceptedTermsVersion(termsVersion);
            user.setTermsAcceptedAt(LocalDateTime.now());
        }
        Users savedUser = userRepository.save(user);

        // publish request otp event
        rabbitMQPublisher.publish(
                "register.otp",
                new OtpRequestedEvent(
                        savedUser.getId(),
                        savedUser.getEmail(),
                        OtpEventType.REGISTER
                )
        );

        String otpToken = jwtService.generateOtpToken(savedUser.getId(), "REGISTER_OTP");

        AuthResponse response = new AuthResponse();
        response.setOtpToken(otpToken);
        response.setExpiresIn(jwtService.getOtpTokenExpirationTime());

        return response;
    }

    public AuthResponse forgotPassword(String email) {

        AuthResponse response = new AuthResponse();

        userRepository.findByEmail(email).ifPresent(user -> {

            if (user.getStatus() != EntityStatus.ACTIVE || !user.isVerified()) {
                return;
            }

            rabbitMQPublisher.publish(
                    "reset.password.otp",
                    new OtpRequestedEvent(
                            user.getId(),
                            user.getEmail(),
                            OtpEventType.PASSWORD_RESET
                    )
            );

            response.setOtpToken(
                    jwtService.generateOtpToken(
                            user.getId(),
                            "PASSWORD_RESET_OTP"
                    )
            );

            response.setExpiresIn(jwtService.getOtpTokenExpirationTime());
        });

        return response;
    }

    public AuthResponse resendOtp(Long userId, OtpEventType eventType) {

        Users user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        String queue;

        switch (eventType) {
            case REGISTER -> {
                if (user.isVerified()) {
                    throw new InvalidOtpException("Account is already verified");
                }
                queue = "register.otp";
            }

            case LOGIN -> {
                if (user.getStatus() != EntityStatus.ACTIVE || !user.isVerified()) {
                    throw new AccountDisabledException("Account is unavailable");
                }
                queue = "login.otp";
            }

            case PASSWORD_RESET -> {
                if (user.getStatus() != EntityStatus.ACTIVE || !user.isVerified()) {
                    throw new AccountDisabledException("Account is unavailable");
                }
                queue = "reset.password.otp";
            }

            default -> throw new IllegalArgumentException("Unsupported OTP event type");
        }

        rabbitMQPublisher.publish(
                queue,
                new OtpRequestedEvent(user.getId(), user.getEmail(), eventType)
        );

        AuthResponse response = new AuthResponse();
        response.setOtpToken(
                jwtService.generateOtpToken(userId, eventType.name() + "_OTP")
        );
        response.setExpiresIn(jwtService.getOtpTokenExpirationTime());

        return response;
    }

    @Transactional
    public void resetPassword(Long userId, String newPassword) {

        Users user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        validatePasswordHistory(userId, newPassword, user.getPasswordHash());

        savePasswordHistory(userId, user.getPasswordHash());

        user.setPasswordHash(passwordEncoder.encode(newPassword));
        userRepository.save(user);

        refreshTokenService.revokeAllUserTokens(userId);
    }

    @Transactional
    public void changePassword(Long userId, String currentPassword, String newPassword) {

        Users user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        if (!passwordEncoder.matches(currentPassword, user.getPasswordHash())) {
            throw new InvalidCredentialsException("Current password is incorrect");
        }

        validatePasswordHistory(userId, newPassword, user.getPasswordHash());

        savePasswordHistory(userId, user.getPasswordHash());

        user.setPasswordHash(passwordEncoder.encode(newPassword));
        userRepository.save(user);

        refreshTokenService.revokeAllUserTokens(userId);
    }

    @Transactional
    public void mustChangePassword(Long userId, String newPassword) throws BadRequestException {

        Users user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        if (!user.isMustChangePassword()) {
            throw new BadRequestException("Mandatory password change is not required");
        }

        validatePasswordHistory(userId, newPassword, user.getPasswordHash());

        savePasswordHistory(userId, user.getPasswordHash());

        user.setPasswordHash(passwordEncoder.encode(newPassword));
        user.setMustChangePassword(false);
        user.setStatus(EntityStatus.ACTIVE);
        user.setVerified(true);

        userRepository.save(user);

        refreshTokenService.revokeAllUserTokens(userId);
    }

    @Transactional
    public void acceptTerms(Long userId) throws BadRequestException {

        Users user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        if (user.isAcceptTerms()) {
            throw new BadRequestException("Terms have already been accepted");
        }

        user.setAcceptTerms(true);
        user.setAcceptedTermsVersion(termsVersion);
        user.setTermsAcceptedAt(LocalDateTime.now());

        userRepository.save(user);
    }

    // Password helper methods
    private void validatePasswordHistory(Long userId, String newPassword, String currentPasswordHash) {

        if (passwordEncoder.matches(newPassword, currentPasswordHash)) {
            throw new PasswordRecentlyUsedException("You cannot reuse your recent passwords");
        }

        List<PasswordHistory> history =
                passwordHistoryRepo.findTop4ByUserIdOrderByCreatedAtDesc(userId);

        boolean previouslyUsed = history.stream()
                .anyMatch(password -> passwordEncoder.matches(
                        newPassword, password.getPasswordHash()
                ));

        if (previouslyUsed) {
            throw new PasswordRecentlyUsedException("You cannot reuse your recent passwords");
        }
    }

    private void savePasswordHistory(Long userId, String currentPasswordHash) {

        passwordHistoryRepo.save(
                PasswordHistory.builder()
                        .userId(userId)
                        .passwordHash(currentPasswordHash)
                        .build()
        );
    }
}
