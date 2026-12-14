package com.rentivo.rental_saas.controller;

import com.rentivo.rental_saas.common.messaging.event.OtpEventType;
import com.rentivo.rental_saas.common.response.ApiResponse;
import com.rentivo.rental_saas.dto.*;
import com.rentivo.rental_saas.entity.Permissions;
import com.rentivo.rental_saas.entity.Users;
import com.rentivo.rental_saas.security.CookieService;
import com.rentivo.rental_saas.security.JwtService;
import com.rentivo.rental_saas.service.AuthService;
import com.rentivo.rental_saas.service.OtpService;
import com.rentivo.rental_saas.service.RefreshTokenService;
import com.rentivo.rental_saas.service.RoleService;
import com.rentivo.rental_saas.utils.AccountType;
import com.rentivo.rental_saas.utils.EntityStatus;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.apache.coyote.BadRequestException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController {
    private final AuthService authService;
    private final OtpService otpService;
    private final RoleService roleService;
    private final CookieService cookieService;
    private final RefreshTokenService refreshTokenService;
    private final JwtService jwtService;

    @PostMapping("/login")
    public ResponseEntity<?> login(@Valid @RequestBody LoginRequest loginRequest) {
        return ResponseEntity.ok(ApiResponse.success(
                200, "Login successful. OTP sent for verification.", authService.login(loginRequest)
        ));
    }

    @PostMapping("/register")
    public ResponseEntity<?> register(@Valid @RequestBody RegisterUserRequest createUserRequest) {
        return ResponseEntity.ok(ApiResponse.success(201, "Registration successful. OTP sent for verification.", authService.registerUser(createUserRequest)));
    }

    @PostMapping("/verify-otp")
    public ResponseEntity<?> verifyOtp(
            @Valid @RequestBody VerifyOtpRequest verifyOtpRequest,
            Authentication authentication,
            HttpServletResponse response
    ) {
        Long userId = (Long) authentication.getPrincipal();

        OtpEventType eventType = OtpEventType.valueOf(
                authentication.getAuthorities()
                        .iterator()
                        .next()
                        .getAuthority()
                        .replace("_OTP", "")
        );

        AuthResponse authResponse = otpService.verifyOtp(
                userId,
                verifyOtpRequest.getOtp(),
                eventType
        );

        if (eventType == OtpEventType.REGISTER ||
                eventType == OtpEventType.LOGIN) {

            cookieService.addAuthenticationCookies(
                    response,
                    authResponse.getAccessToken(),
                    authResponse.getRefreshToken()
            );
        }

        return ResponseEntity.ok(
                ApiResponse.success(
                        200,
                        "OTP verified successfully",
                        authResponse
                )
        );
    }

    @PostMapping("/resend-otp")
    public ResponseEntity<?> resendOtp(Authentication authentication) {

        Long userId = (Long) authentication.getPrincipal();

        String authority = authentication.getAuthorities()
                .iterator()
                .next()
                .getAuthority();

        OtpEventType eventType = OtpEventType.valueOf(
                authority.replace("_OTP", "")
        );

        return ResponseEntity.ok(
                ApiResponse.success(
                        200,
                        "OTP resent successfully",
                        authService.resendOtp(userId, eventType)
                )
        );
    }

    @PostMapping("/forgot-password")
    public ResponseEntity<?> forgotPassword(
            @Valid @RequestBody ForgotPasswordRequest request
    ) {
        AuthResponse response = authService.forgotPassword(request.getEmail());

        return ResponseEntity.ok(
                ApiResponse.success(
                        200,
                        "If an account exists with that email, a password reset OTP will be sent.",
                        response
                )
        );
    }

    @PostMapping("/reset-password")
    public ResponseEntity<?> resetPassword(
            @Valid @RequestBody ResetPasswordRequest request,
            Authentication authentication,
            HttpServletResponse response
    ) {
        Long userId = (Long) authentication.getPrincipal();

        authService.resetPassword(userId, request.getNewPassword());

        cookieService.clearAuthenticationCookies(response);

        return ResponseEntity.ok(
                ApiResponse.success(200, "Password reset successfully", null)
        );
    }

    @PostMapping("/change-password")
    public ResponseEntity<?> changePassword(
            @Valid @RequestBody ChangePasswordRequest request,
            Authentication authentication,
            HttpServletResponse response
    ) {
        Users user = (Users) authentication.getPrincipal();

        authService.changePassword(
                user.getId(),
                request.getCurrentPassword(),
                request.getNewPassword()
        );

        cookieService.clearAuthenticationCookies(response);

        return ResponseEntity.ok(
                ApiResponse.success(200, "Password changed successfully", null)
        );
    }

    @PostMapping("/change-password-required")
    public ResponseEntity<?> mustChangePassword(
            @Valid @RequestBody ResetPasswordRequest request,
            Authentication authentication,
            HttpServletResponse response
    ) throws BadRequestException {
        Long userId = (Long) authentication.getPrincipal();

        authService.mustChangePassword(userId, request.getNewPassword());

        cookieService.clearAuthenticationCookies(response);

        return ResponseEntity.ok(
                ApiResponse.success(200, "Password changed successfully", null)
        );
    }

    @PostMapping("/accept-terms")
    public ResponseEntity<?> acceptTerms(Authentication authentication) throws BadRequestException {

        Users user = (Users) authentication.getPrincipal();

        authService.acceptTerms(user.getId());

        return ResponseEntity.ok(
                ApiResponse.success(200, "Terms and conditions accepted successfully", null)
        );
    }

    @PostMapping("/refresh")
    public ResponseEntity<?> refreshToken(
            @CookieValue(name = "REFRESH_TOKEN", required = false) String refreshToken,
            HttpServletResponse response
    ) {
        if (refreshToken == null || refreshToken.isBlank()) {
            throw new BadCredentialsException("Refresh token is missing.");
        }

        RefreshTokenService.RotatedToken rotatedToken =
                refreshTokenService.rotateRefreshToken(refreshToken);

        Users user = rotatedToken.user();

        String newAccessToken = jwtService.generateAccessToken(
                user.getEmail(),
                user.getRole().getRoleName(),
                user.getRole().getPermissions().stream()
                        .map(Permissions::getPermissionName)
                        .toList()
        );

        cookieService.addAuthenticationCookies(
                response,
                newAccessToken,
                rotatedToken.refreshToken()
        );

        return ResponseEntity.ok(
                ApiResponse.success(
                        200,
                        "Session refreshed successfully.",
                        null
                )
        );
    }

    @PostMapping("/logout")
    public ResponseEntity<?> logout(
            @CookieValue(name = "REFRESH_TOKEN", required = false) String refreshToken,
            HttpServletResponse response
    ) {
        if (refreshToken != null && !refreshToken.isBlank()) {
            refreshTokenService.revokeToken(refreshToken);
        }

        cookieService.clearAuthenticationCookies(response);

        return ResponseEntity.ok(
                ApiResponse.success(
                        200,
                        "Logged out successfully.",
                        null
                )
        );
    }

    @PostMapping("/roles")
    public ResponseEntity<?> createRole(@Valid @RequestBody CreateRoleRequest createRoleRequest, Authentication authentication) {
        Users user = (Users) authentication.getPrincipal();
        roleService.createRole(createRoleRequest, user);
        return ResponseEntity.status(HttpStatus.CREATED).body(
                ApiResponse.success(201, "Role created successfully", null)
        );
    }

    @GetMapping("/roles")
    public ResponseEntity<?> getRoles(
            @RequestParam(required = false) Integer accountType,
            @RequestParam(required = false) Integer status,
            @RequestParam(defaultValue = "0") int pageNumber,
            @RequestParam(defaultValue = "10") int size,
            Authentication authentication
    ) {
        Users user = (Users) authentication.getPrincipal();

        AccountType type = accountType != null
                ? AccountType.fromCode(accountType)
                : null;

        EntityStatus entityStatus = status != null
                ? EntityStatus.fromCode(status)
                : null;

        PageRequest pageRequest = PageRequest.of(pageNumber, size, Sort.by(Sort.Direction.DESC, "createdAt"));

        return ResponseEntity.ok(ApiResponse.success(
                200,
                "Roles fetched successfully",
                roleService.fetchRoles(entityStatus, type, pageRequest, user)
        ));
    }

    @GetMapping("/roles/{id}")
    public ResponseEntity<?> getRoleById(
            @PathVariable Long id,
            Authentication authentication
    ) {
        Users user = (Users) authentication.getPrincipal();

        return ResponseEntity.ok(ApiResponse.success(
                200,
                "Role fetched successfully",
                roleService.fetchRoleById(id, user)
        ));
    }

    @GetMapping("/permissions")
    public ResponseEntity<?> fetchPermissions(Authentication authentication) {

        Users user = (Users) authentication.getPrincipal();

        return ResponseEntity.ok(
                ApiResponse.success(
                        200,
                        "Permissions fetched successfully",
                        roleService.fetchPermissions(user)
                )
        );
    }

    @PutMapping("/roles/{id}")
    public ResponseEntity<?> updateRole(
            @PathVariable Long id,
            @Valid @RequestBody CreateRoleRequest request,
            Authentication authentication
    ) {
        Users user = (Users) authentication.getPrincipal();

        roleService.updateRole(id, request, user);

        return ResponseEntity.ok(ApiResponse.success(
                200, "Role updated successfully", null
        ));
    }

    @PatchMapping("/roles/{id}/status")
    public ResponseEntity<?> updateRoleStatus(
            @PathVariable Long id,
            @Valid @RequestBody UpdateStatusRequest request,
            Authentication authentication
    ) throws BadRequestException {
        Users user = (Users) authentication.getPrincipal();

        roleService.updateRoleStatus(id, request, user);

        return ResponseEntity.ok(ApiResponse.success(
                200, "Role status updated successfully", null
        ));
    }
}
