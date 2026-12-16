package com.rentivo.rental_saas.service;

import com.rentivo.rental_saas.common.exception.ResourceAlreadyExistsException;
import com.rentivo.rental_saas.common.exception.ResourceNotFoundException;
import com.rentivo.rental_saas.common.response.PageResponseDto;
import com.rentivo.rental_saas.common.response.PageResponseMapper;
import com.rentivo.rental_saas.dto.CreateRoleRequest;
import com.rentivo.rental_saas.dto.FetchReferenceData;
import com.rentivo.rental_saas.dto.FetchRoleResponse;
import com.rentivo.rental_saas.dto.UpdateStatusRequest;
import com.rentivo.rental_saas.entity.Permissions;
import com.rentivo.rental_saas.entity.Roles;
import com.rentivo.rental_saas.entity.Users;
import com.rentivo.rental_saas.repository.PermissionsRepo;
import com.rentivo.rental_saas.repository.RolesRepo;
import com.rentivo.rental_saas.utils.AccountType;
import com.rentivo.rental_saas.utils.EntityStatus;
import lombok.RequiredArgsConstructor;
import org.apache.coyote.BadRequestException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class RoleService {

    private final RolesRepo roleRepo;
    private final PermissionsRepo permissionsRepo;

    @Transactional
    public void createRole(CreateRoleRequest request, Users user) {

        boolean isSuperAdmin = "SUPER_ADMIN".equals(
                user.getRole().getRoleName()
        );

        // Account type comes from the authenticated user
        AccountType accountType = user.getAccountType();

        // Check duplicate custom role names for the creator
        if (roleRepo.existsByRoleNameAndAccountTypeAndOwner(
                request.getRoleName(), accountType, user)) {

            throw new ResourceAlreadyExistsException(
                    "Role already exists"
            );
        }

        // Fetch selected permissions
        Set<Permissions> permissions = new HashSet<>(
                permissionsRepo.findAllById(request.getPermissionIds())
        );

        // Validate that all permissions exist
        if (permissions.size() != request.getPermissionIds().size()) {
            throw new ResourceNotFoundException(
                    "One or more permissions do not exist"
            );
        }

        // Validate account-type eligibility
        boolean hasInvalidPermissions = permissions.stream()
                .anyMatch(permission ->
                        !permission.getAllowedAccountTypes()
                                .contains(accountType)
                );

        if (hasInvalidPermissions) {
            throw new AccessDeniedException(
                    "One or more permissions are unavailable for your account type"
            );
        }

        // Prevent privilege escalation for non-super admins
        if (!isSuperAdmin) {

            Set<Permissions> userPermissions =
                    user.getRole().getPermissions();

            if (!userPermissions.containsAll(permissions)) {
                throw new AccessDeniedException(
                        "You cannot assign permissions you do not possess"
                );
            }
        }

        // Create custom role
        Roles role = new Roles();
        role.setRoleName(request.getRoleName());
        role.setAccountType(accountType);
        role.setPermissions(permissions);
        role.setStatus(EntityStatus.ACTIVE);

        role.setSystemRole(false);
        role.setOwner(user);

        roleRepo.save(role);
    }

    @Transactional(readOnly = true)
    public PageResponseDto<FetchRoleResponse> fetchRoles(
            EntityStatus status,
            AccountType accountType,
            Pageable pageable,
            Users user
    ) {
        boolean isSuperAdmin = "SUPER_ADMIN".equals(
                user.getRole().getRoleName()
        );

        Page<Roles> roles;

        if (isSuperAdmin) {
            roles = roleRepo.findAllWithFilters(status, accountType, pageable);
        } else {
            AccountType userAccountType = user.getAccountType();

            if (userAccountType != AccountType.AGENCY &&
                    userAccountType != AccountType.LANDLORD) {
                throw new AccessDeniedException("You cannot access roles");
            }

            if (accountType != null && accountType != userAccountType) {
                throw new AccessDeniedException("You cannot access roles for this account type");
            }

            roles = roleRepo.findVisibleRoles(
                    status != null ? status : EntityStatus.ACTIVE,
                    userAccountType,
                    user,
                    pageable
            );
        }

        Page<FetchRoleResponse> mappedRoles = roles.map(role ->
                new FetchRoleResponse(
                        role.getId(),
                        role.getRoleName(),
                        role.getAccountType(),
                        role.getPermissions().stream()
                                .map(Permissions::getId)
                                .collect(Collectors.toSet()),
                        role.getStatus().name(),
                        role.isSystemRole(),
                        role.getOwner() != null ? role.getOwner().getId() : null,
                        role.getCreatedAt(),
                        role.getUpdatedAt()
                )
        );

        return PageResponseMapper.toPageResponse(mappedRoles);
    }

    @Transactional(readOnly = true)
    public FetchRoleResponse fetchRoleById(Long id, Users user) {

        Roles role = roleRepo.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Role not found"));

        boolean isSuperAdmin = "SUPER_ADMIN".equals(
                user.getRole().getRoleName()
        );

        if (!isSuperAdmin) {

            AccountType userAccountType = user.getAccountType();

            if (userAccountType != AccountType.AGENCY &&
                    userAccountType != AccountType.LANDLORD) {
                throw new AccessDeniedException("You cannot access roles");
            }

            boolean isVisible = role.getAccountType() == userAccountType &&
                    (role.isSystemRole() || user.equals(role.getOwner()));

            if (!isVisible) {
                throw new AccessDeniedException("You cannot access this role");
            }
        }

        return new FetchRoleResponse(
                role.getId(),
                role.getRoleName(),
                role.getAccountType(),
                role.getPermissions().stream()
                        .map(Permissions::getId)
                        .collect(Collectors.toSet()),
                role.getStatus().name(),
                role.isSystemRole(),
                role.getOwner() != null ? role.getOwner().getId() : null,
                role.getCreatedAt(),
                role.getUpdatedAt()
        );
    }

    @Transactional(readOnly = true)
    public List<FetchReferenceData> fetchPermissions(Users user) {

        return permissionsRepo.findAll().stream()
                .filter(permission ->
                        permission.getAllowedAccountTypes()
                                .contains(user.getAccountType())
                )
                .map(permission -> new FetchReferenceData(
                        permission.getId(),
                        permission.getPermissionName()
                ))
                .toList();
    }

    @Transactional
    public void updateRole(Long id, CreateRoleRequest request, Users user) {

        Roles role = roleRepo.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Role not found"));

        boolean isSuperAdmin = validateRoleAccess(user, role);

        if (role.isSystemRole()) {
            throw new AccessDeniedException(
                    "System roles cannot be modified"
            );
        }

        AccountType accountType = role.getAccountType();

        // Duplicate name validation
        boolean duplicate = roleRepo.existsByRoleNameAndAccountTypeAndOwner(
                request.getRoleName(), accountType, role.getOwner()
        );

        if (!role.getRoleName().equals(request.getRoleName()) && duplicate) {
            throw new ResourceAlreadyExistsException("Role already exists");
        }

        // Fetch permissions
        Set<Permissions> permissions = new HashSet<>(
                permissionsRepo.findAllById(request.getPermissionIds())
        );

        if (permissions.size() != request.getPermissionIds().size()) {
            throw new ResourceNotFoundException(
                    "One or more permissions do not exist"
            );
        }

        // Validate account-type eligibility
        boolean hasInvalidPermissions = permissions.stream()
                .anyMatch(permission ->
                        !permission.getAllowedAccountTypes()
                                .contains(accountType)
                );

        if (hasInvalidPermissions) {
            throw new AccessDeniedException(
                    "One or more permissions are unavailable for this account type"
            );
        }

        // Prevent privilege escalation for non-super admins
        if (!isSuperAdmin) {
            Set<Permissions> userPermissions =
                    user.getRole().getPermissions();

            if (!userPermissions.containsAll(permissions)) {
                throw new AccessDeniedException(
                        "You cannot assign permissions you do not possess"
                );
            }
        }

        role.setRoleName(request.getRoleName());
        role.setPermissions(permissions);

        roleRepo.save(role);
    }

    @Transactional
    public void updateRoleStatus(Long id, UpdateStatusRequest request, Users user) throws BadRequestException {

        Roles role = roleRepo.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Role not found"));

        validateRoleAccess(user, role);

        EntityStatus status = EntityStatus.fromCode(request.getStatus());

        if (status == EntityStatus.DISABLED &&
                !StringUtils.hasText(request.getReason())) {
            throw new BadRequestException(
                    "A reason is required when disabling a role"
            );
        }

        role.setStatus(status);
        role.setStatusReason(request.getReason());

        roleRepo.save(role);
    }

    // Helper methods
    private boolean validateRoleAccess(Users user, Roles role) {

        boolean isSuperAdmin = "SUPER_ADMIN".equals(
                user.getRole().getRoleName()
        );

        // Protect Super Admin system role
        if ("SUPER_ADMIN".equals(role.getRoleName())) {
            throw new AccessDeniedException(
                    "Super Admin role cannot be modified"
            );
        }

        // System roles cannot be modified
        if (role.isSystemRole()) {
            throw new AccessDeniedException(
                    "System roles cannot be modified"
            );
        }

        // Custom roles can only be modified by their owners
        if (!Objects.equals(
                role.getOwner().getId(),
                user.getId()
        )) {
            throw new AccessDeniedException(
                    "You cannot modify this role"
            );
        }

        return isSuperAdmin;
    }
}
