package com.rentivo.rental_saas.service;

import com.rentivo.rental_saas.common.exception.ResourceAlreadyExistsException;
import com.rentivo.rental_saas.common.exception.ResourceNotFoundException;
import com.rentivo.rental_saas.common.messaging.event.AccountCreatedEvent;
import com.rentivo.rental_saas.common.messaging.publisher.RabbitMQPublisher;
import com.rentivo.rental_saas.common.response.PageResponseDto;
import com.rentivo.rental_saas.common.response.PageResponseMapper;
import com.rentivo.rental_saas.dto.CreateUserRequest;
import com.rentivo.rental_saas.dto.FetchUserResponse;
import com.rentivo.rental_saas.dto.UpdateStatusRequest;
import com.rentivo.rental_saas.entity.Agencies;
import com.rentivo.rental_saas.entity.Permissions;
import com.rentivo.rental_saas.entity.Roles;
import com.rentivo.rental_saas.entity.Users;
import com.rentivo.rental_saas.repository.AgencyRepo;
import com.rentivo.rental_saas.repository.PropertyRepo;
import com.rentivo.rental_saas.repository.RolesRepo;
import com.rentivo.rental_saas.repository.UserRepo;
import com.rentivo.rental_saas.utils.*;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.RandomStringUtils;
import org.apache.coyote.BadRequestException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class UserManagementService {

    private final UserRepo userRepo;
    private final AgencyRepo agencyRepo;
    private final PropertyRepo propertyRepo;
    private final RolesRepo rolesRepo;
    private final PasswordEncoder passwordEncoder;
    private final RabbitMQPublisher rabbitMQPublisher;

    private static boolean isIsSuperAdmin(Users currentUser, Users user) {
        boolean isSuperAdmin = "SUPER_ADMIN".equals(
                currentUser.getRole().getRoleName()
        );

        // Prevent modifying users outside the creator's account
        if (!isSuperAdmin) {
            if (currentUser.getAccountType() != user.getAccountType()
                    || !Objects.equals(currentUser.getAgencyId(), user.getAgencyId())
                    || !Objects.equals(currentUser.getLandlordId(), user.getLandlordId())) {
                throw new AccessDeniedException(
                        "You are not authorized to update this user"
                );
            }
        }

        // Prevent modifying protected accounts
        if ("SUPER_ADMIN".equals(user.getRole().getRoleName()) && !isSuperAdmin) {
            throw new AccessDeniedException(
                    "You cannot modify a Super Admin account"
            );
        }
        return isSuperAdmin;
    }

    @Transactional(readOnly = true)
    public FetchUserResponse fetchCurrentUser(Long userId) {

        Users user = userRepo.findByIdWithRoleAndPermissions(userId)
                .orElseThrow(() ->
                        new ResourceNotFoundException("User not found")
                );

        return mapToFetchUserResponse(user);
    }

    @Transactional(readOnly = true)
    public FetchUserResponse fetchUserDetails(Long userId, Users loggedInUser) {

        Users user;

        if (Objects.equals(loggedInUser.getRole().getRoleName(), "SUPER_ADMIN")) {
            user = userRepo.findByIdWithRoleAndPermissions(userId)
                    .orElseThrow(() ->
                            new ResourceNotFoundException("User not found"));
        } else if (Objects.equals(loggedInUser.getRole().getRoleName(), "AGENCY_ADMIN")) {
            user = userRepo.findByIdAndAgencyId(userId, loggedInUser.getAgencyId())
                    .orElseThrow(() ->
                            new ResourceNotFoundException("User not found"));
        } else {
            if (!loggedInUser.getId().equals(userId)) {
                throw new AccessDeniedException("You cannot view this user");
            }

            user = userRepo.findByIdWithRoleAndPermissions(userId)
                    .orElseThrow(() ->
                            new ResourceNotFoundException("User not found"));
        }

        return mapToFetchUserResponse(user);
    }

    @Transactional
    public void createUser(CreateUserRequest request, Users creator) {

        AccountType accountType = creator.getAccountType();

        boolean isSuperAdmin = "SUPER_ADMIN".equals(
                creator.getRole().getRoleName()
        );

        // Validate duplicate email
        if (userRepo.existsByEmail(request.getEmail())) {
            throw new ResourceAlreadyExistsException("Email already exists");
        }

        // Validate duplicate phone number
        if (userRepo.existsByPhoneNumber(request.getPhoneNumber())) {
            throw new ResourceAlreadyExistsException("Phone number already exists");
        }

        // Fetch and validate role
        Roles role = rolesRepo.findById(request.getRoleId())
                .orElseThrow(() ->
                        new ResourceNotFoundException("Role not found")
                );

        if (role.getAccountType() != accountType) {
            throw new AccessDeniedException(
                    "You cannot assign a role from another account type"
            );
        }

        if (role.isSystemRole()) {
            // System roles can be assigned
        } else if (!isSuperAdmin && !creator.equals(role.getOwner())) {
            throw new AccessDeniedException(
                    "You cannot assign a role you do not own"
            );
        }

        // Generate temporary password
        String temporaryPassword = RandomStringUtils.secure()
                .nextAlphanumeric(12);

        Users user = new Users();
        user.setFirstName(request.getFirstName());
        user.setLastName(request.getLastName());
        user.setEmail(request.getEmail());
        user.setPhoneNumber(request.getPhoneNumber());
        user.setPasswordHash(passwordEncoder.encode(temporaryPassword));

        user.setAccountType(accountType);
        user.setRole(role);

        // Assign ownership
        if (creator.getAgencyId() != null) {
            user.setAgencyId(creator.getAgencyId());
        }

        if (creator.getLandlordId() != null) {
            user.setLandlordId(creator.getLandlordId());
        }

        user.setVerified(false);
        user.setAcceptTerms(false);
        user.setMustChangePassword(true);
        user.setStatus(EntityStatus.PENDING);
        user.setOnboardingStatus(OnboardingStatus.COMPLETED);
        user.setCreatedBy(creator);

        userRepo.save(user);

        // Email invitation / OTP initiation comes next
        rabbitMQPublisher.publish(
                "account.created",
                new AccountCreatedEvent(
                        user.getId(),
                        user.getEmail(),
                        temporaryPassword
                )
        );
    }

    @Transactional(readOnly = true)
    public PageResponseDto<FetchUserResponse> fetchAllUsers(
            EntityStatus status,
            String search,
            Pageable pageable,
            Users currentUser) {

        if (!userRepo.existsById(currentUser.getId())) {
            throw new ResourceNotFoundException("User not found");
        }

        search = (search == null || search.isBlank()) ? null : search.trim();

        String roleName = currentUser.getRole().getRoleName();

        Long agencyId = null;
        Long landlordId = null;

        switch (roleName) {
            case "SUPER_ADMIN" -> {
                // Can fetch all users
            }
            case "AGENCY_ADMIN" -> agencyId = currentUser.getAgencyId();
            case "LANDLORD" -> landlordId = currentUser.getLandlordId();
            default -> throw new AccessDeniedException(
                    "You are not authorized to fetch users"
            );
        }

        Page<Users> users = userRepo.findAllWithFilters(
                status, search, agencyId, landlordId, pageable
        );

        Page<FetchUserResponse> mapped = users.map(this::mapToFetchUserResponse);

        return PageResponseMapper.toPageResponse(mapped);
    }

    @Transactional
    public void updateUser(Long id, CreateUserRequest request, Users currentUser) {

        Users user = userRepo.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        boolean isSuperAdmin = isIsSuperAdmin(currentUser, user);

        // Validate duplicate email
        if (!user.getEmail().equalsIgnoreCase(request.getEmail())
                && userRepo.existsByEmail(request.getEmail())) {
            throw new ResourceAlreadyExistsException("Email already exists");
        }

        // Validate duplicate phone number
        if (!user.getPhoneNumber().equals(request.getPhoneNumber())
                && userRepo.existsByPhoneNumber(request.getPhoneNumber())) {
            throw new ResourceAlreadyExistsException("Phone number already exists");
        }

        // Fetch and validate role
        Roles role = rolesRepo.findById(request.getRoleId())
                .orElseThrow(() ->
                        new ResourceNotFoundException("Role not found")
                );

        if (role.getAccountType() != user.getAccountType()) {
            throw new AccessDeniedException(
                    "You cannot assign a role from another account type"
            );
        }

        if (role.isSystemRole()) {
            // System roles can be assigned
        } else if (!isSuperAdmin && !currentUser.equals(role.getOwner())) {
            throw new AccessDeniedException(
                    "You cannot assign a role you do not own"
            );
        }

        // Update user details
        user.setFirstName(request.getFirstName());
        user.setLastName(request.getLastName());
        user.setEmail(request.getEmail());
        user.setPhoneNumber(request.getPhoneNumber());
        user.setRole(role);

        userRepo.save(user);
    }

    // HELPER METHODS

    @Transactional
    public void updateUserStatus(Long id, UpdateStatusRequest request, Users currentUser) throws BadRequestException {

        Users user = userRepo.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        boolean isSuperAdmin = "SUPER_ADMIN".equals(
                currentUser.getRole().getRoleName()
        );

        // Validate ownership
        if (!isSuperAdmin) {
            if (currentUser.getAccountType() != user.getAccountType()
                    || !Objects.equals(currentUser.getAgencyId(), user.getAgencyId())
                    || !Objects.equals(currentUser.getLandlordId(), user.getLandlordId())) {
                throw new AccessDeniedException(
                        "You are not authorized to update this user's status"
                );
            }
        }

        // Prevent modifying protected accounts
//        if ("SUPER_ADMIN".equals(user.getRole().getRoleName())) {
//            throw new AccessDeniedException(
//                    "You cannot change the status of a Super Admin account"
//            );
//        }

        EntityStatus status = EntityStatus.fromCode(request.getStatus());

        if (status == EntityStatus.DISABLED &&
                !StringUtils.hasText(request.getReason())) {
            throw new BadRequestException(
                    "A reason is required when disabling a user"
            );
        }

        user.setStatus(status);
        user.setStatusReason(request.getReason());

        userRepo.save(user);
    }

    private FetchUserResponse mapToFetchUserResponse(Users user) {

        OnboardingStatusResponse onboarding = getOnboardingStatus(user);

        return new FetchUserResponse(
                user.getId(),
                user.getFirstName(),
                user.getLastName(),
                user.getEmail(),
                user.getPhoneNumber(),
                user.getAccountType(),
                user.getRole().getRoleName(),
                onboarding,
                user.isVerified(),
                user.getStatus().name(),
                user.getRole().getPermissions()
                        .stream()
                        .map(Permissions::getPermissionName)
                        .collect(Collectors.toSet()),
                user.isAcceptTerms(),
                user.getCreatedAt(),
                user.getCreatedBy() != null
                        ? user.getCreatedBy().getId()
                        : null,
                user.getUpdatedAt()
        );
    }

    private OnboardingStatusResponse getOnboardingStatus(Users user) {

        OnboardingStatus status = user.getOnboardingStatus();

        if (status == OnboardingStatus.PENDING_VERIFICATION
                || status == OnboardingStatus.PENDING_APPROVAL) {
            return new OnboardingStatusResponse(
                    status, false, false, OnboardingStep.COMPLETED
            );
        }

        if (user.getAccountType() == AccountType.TENANT) {
            return new OnboardingStatusResponse(
                    OnboardingStatus.COMPLETED, false, false,
                    OnboardingStep.COMPLETED
            );
        }

        boolean agencyCreated = false;
        boolean propertyAdded = false;

        if (user.getAccountType() == AccountType.AGENCY) {

            Optional<Agencies> agency =
                    agencyRepo.findByCreatedBy_Id(user.getId());

            agencyCreated = agency.isPresent();

            if (agencyCreated) {
                propertyAdded = propertyRepo.existsByAgency_Id(
                        agency.get().getId()
                );
            }

        } else if (user.getAccountType() == AccountType.LANDLORD) {
            propertyAdded = propertyRepo.existsByLandlordId(user.getId());
        }

        OnboardingStep nextStep = switch (user.getAccountType()) {
            case AGENCY -> !agencyCreated
                    ? OnboardingStep.CREATE_AGENCY
                    : !propertyAdded
                    ? OnboardingStep.ADD_PROPERTY
                    : OnboardingStep.COMPLETED;

            case LANDLORD -> propertyAdded
                    ? OnboardingStep.COMPLETED
                    : OnboardingStep.ADD_PROPERTY;

            default -> OnboardingStep.COMPLETED;
        };

        return new OnboardingStatusResponse(
                nextStep == OnboardingStep.COMPLETED
                        ? OnboardingStatus.COMPLETED
                        : OnboardingStatus.IN_PROGRESS,
                agencyCreated,
                propertyAdded,
                nextStep
        );
    }
}