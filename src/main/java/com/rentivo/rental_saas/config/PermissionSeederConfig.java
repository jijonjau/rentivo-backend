package com.rentivo.rental_saas.config;

import com.rentivo.rental_saas.entity.Permissions;
import com.rentivo.rental_saas.repository.PermissionsRepo;
import com.rentivo.rental_saas.utils.AccountType;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;

import java.util.Map;
import java.util.Set;

@Configuration
public class PermissionSeederConfig {

    @Bean
    @Order(0)
    CommandLineRunner seedPermissions(PermissionsRepo repo) {
        return args -> {

            Map<String, Set<AccountType>> permissions = Map.ofEntries(

                    // Agency management
                    Map.entry("CAN_CREATE_AGENCY", Set.of(AccountType.AGENCY)),
                    Map.entry("CAN_VIEW_AGENCY", Set.of(AccountType.PLATFORM, AccountType.AGENCY)),
                    Map.entry("CAN_UPDATE_AGENCY", Set.of(AccountType.AGENCY)),
                    Map.entry("CAN_ENABLE_DISABLE_AGENCY", Set.of(AccountType.PLATFORM, AccountType.AGENCY)),

                    // User management
                    Map.entry("CAN_CREATE_USER", Set.of(AccountType.PLATFORM, AccountType.AGENCY, AccountType.LANDLORD)),
                    Map.entry("CAN_VIEW_USER", Set.of(AccountType.PLATFORM, AccountType.AGENCY, AccountType.LANDLORD)),
                    Map.entry("CAN_UPDATE_USER", Set.of(AccountType.PLATFORM, AccountType.AGENCY, AccountType.LANDLORD)),
                    Map.entry("CAN_ENABLE_DISABLE_USER", Set.of(AccountType.PLATFORM, AccountType.AGENCY, AccountType.LANDLORD)),

                    // Property management
                    Map.entry("CAN_CREATE_PROPERTY", Set.of(AccountType.AGENCY, AccountType.LANDLORD)),
                    Map.entry("CAN_VIEW_PROPERTY", Set.of(AccountType.PLATFORM, AccountType.AGENCY, AccountType.LANDLORD, AccountType.TENANT)),
                    Map.entry("CAN_UPDATE_PROPERTY", Set.of(AccountType.AGENCY, AccountType.LANDLORD)),
                    Map.entry("CAN_ENABLE_DISABLE_PROPERTY", Set.of(AccountType.AGENCY, AccountType.LANDLORD)),
                    Map.entry("CAN_CREATE_PROPERTY_IMAGE", Set.of(AccountType.AGENCY, AccountType.LANDLORD)),
                    Map.entry("CAN_DELETE_PROPERTY_IMAGE", Set.of(AccountType.AGENCY, AccountType.LANDLORD)),
                    Map.entry("CAN_UPDATE_PROPERTY_PRIMARY_IMAGE", Set.of(AccountType.AGENCY, AccountType.LANDLORD)),

                    // Role management
                    Map.entry("CAN_CREATE_ROLE", Set.of(AccountType.PLATFORM, AccountType.AGENCY, AccountType.LANDLORD)),
                    Map.entry("CAN_VIEW_ROLE", Set.of(AccountType.PLATFORM, AccountType.AGENCY, AccountType.LANDLORD)),
                    Map.entry("CAN_UPDATE_ROLE", Set.of(AccountType.PLATFORM, AccountType.AGENCY, AccountType.LANDLORD)),
                    Map.entry("CAN_ENABLE_DISABLE_ROLE", Set.of(AccountType.PLATFORM, AccountType.AGENCY, AccountType.LANDLORD)),

                    // Payments
                    Map.entry("CAN_VIEW_PAYMENTS", Set.of(AccountType.PLATFORM, AccountType.LANDLORD, AccountType.TENANT)),

                    // Settings
                    Map.entry("CAN_VIEW_SETTINGS", Set.of(AccountType.PLATFORM, AccountType.AGENCY, AccountType.LANDLORD))
            );

            permissions.forEach((name, accountTypes) -> {
                Permissions permission = repo.findByPermissionName(name)
                        .orElseGet(Permissions::new);

                permission.setPermissionName(name);
                permission.setAllowedAccountTypes(accountTypes);

                repo.save(permission);
            });
        };
    }
}
