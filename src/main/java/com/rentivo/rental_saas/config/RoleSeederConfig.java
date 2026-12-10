package com.rentivo.rental_saas.config;

import com.rentivo.rental_saas.entity.Permissions;
import com.rentivo.rental_saas.entity.Roles;
import com.rentivo.rental_saas.repository.PermissionsRepo;
import com.rentivo.rental_saas.repository.RolesRepo;
import com.rentivo.rental_saas.utils.AccountType;
import com.rentivo.rental_saas.utils.EntityStatus;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Configuration
public class RoleSeederConfig {

    @Value("${rentivo.seeder.enabled}")
    private boolean seedEnabled;

    @Bean
    @Order(1)
    CommandLineRunner seedSystemRoles(
            RolesRepo roleRepo,
            PermissionsRepo permissionsRepo
    ) {
        return args -> {
            if (!seedEnabled) return;

            List<Permissions> permissions = permissionsRepo.findAll();

            List<String> landlordPermissions = List.of(
                    "CAN_CREATE_PROPERTY",
                    "CAN_VIEW_PROPERTY",
                    "CAN_UPDATE_PROPERTY",
                    "CAN_ENABLE_DISABLE_PROPERTY",
                    "CAN_CREATE_ROLE",
                    "CAN_VIEW_ROLE",
                    "CAN_UPDATE_ROLE",
                    "CAN_ENABLE_DISABLE_ROLE",
                    "CAN_CREATE_USER",
                    "CAN_VIEW_USER",
                    "CAN_UPDATE_USER",
                    "CAN_ENABLE_DISABLE_USER",
                    "CAN_CREATE_USER",
                    "CAN_VIEW_USER",
                    "CAN_UPDATE_USER",
                    "CAN_ENABLE_DISABLE_USER",
                    "CAN_VIEW_PAYMENTS",
                    "CAN_VIEW_SETTINGS",
                    "CAN_CREATE_PROPERTY_IMAGE",
                    "CAN_DELETE_PROPERTY_IMAGE",
                    "CAN_UPDATE_PROPERTY_PRIMARY_IMAGE"
            );

            List<String> agencyAdminPermissions = Stream.concat(
                    landlordPermissions.stream(),
                    Stream.of(
                            "CAN_CREATE_AGENCY",
                            "CAN_VIEW_AGENCY",
                            "CAN_UPDATE_AGENCY",
                            "CAN_ENABLE_DISABLE_AGENCY"
                    )
            ).distinct().toList();

            Map<String, List<String>> rolePermissions = Map.of(
                    "SUPER_ADMIN", permissions.stream()
                            .map(Permissions::getPermissionName)
                            .toList(),

                    "TENANT", List.of(
                            "CAN_VIEW_PAYMENTS",
                            "CAN_VIEW_PROPERTY"
                    ),

                    "LANDLORD", landlordPermissions,
                    "AGENCY_ADMIN", agencyAdminPermissions
            );

            Map<String, AccountType> accountTypes = Map.of(
                    "SUPER_ADMIN", AccountType.PLATFORM,
                    "TENANT", AccountType.TENANT,
                    "LANDLORD", AccountType.LANDLORD,
                    "AGENCY_ADMIN", AccountType.AGENCY
            );

            rolePermissions.forEach((roleName, permissionNames) -> {

                Roles role = roleRepo
                        .findByRoleNameAndAccountTypeAndSystemRole(
                                roleName,
                                accountTypes.get(roleName),
                                true
                        )
                        .orElseGet(() -> {
                            Roles newRole = new Roles();
                            newRole.setRoleName(roleName);
                            newRole.setAccountType(accountTypes.get(roleName));
                            newRole.setSystemRole(true);
                            newRole.setOwner(null);
                            newRole.setStatus(EntityStatus.ACTIVE);
                            return newRole;
                        });

                Set<Permissions> assignedPermissions = permissions.stream()
                        .filter(permission ->
                                permissionNames.contains(permission.getPermissionName())
                        )
                        .filter(permission ->
                                permission.getAllowedAccountTypes()
                                        .contains(accountTypes.get(roleName))
                        )
                        .collect(Collectors.toSet());

                role.setPermissions(assignedPermissions);

                roleRepo.save(role);
            });
        };
    }
}
