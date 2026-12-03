package com.rentivo.rental_saas.config;

import com.rentivo.rental_saas.entity.Permissions;
import com.rentivo.rental_saas.repository.PermissionsRepo;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;

import java.util.List;

@Configuration
public class PermissionSeederConfig {

    @Bean
    @Order(0)
    CommandLineRunner seedPermissions(PermissionsRepo repo) {
        return args -> {
            List<String> permissions = List.of(
                    "CAN_VIEW_ALL_AGENCIES",
                    "CAN_CREATE_AGENCY",
                    "CAN_VIEW_AGENCY",
                    "CAN_UPDATE_AGENCY",
                    "CAN_ENABLE_DISABLE_AGENCY",

                    "CAN_VIEW_ALL_USERS",
                    "CAN_CREATE_USER",
                    "CAN_VIEW_USER",
                    "CAN_UPDATE_USER",
                    "CAN_ENABLE_DISABLE_USER",

                    "CAN_VIEW_ALL_PROPERTIES",
                    "CAN_CREATE_PROPERTY",
                    "CAN_VIEW_PROPERTY",
                    "CAN_UPDATE_PROPERTY",
                    "CAN_ENABLE_DISABLE_PROPERTY",
                    "CAN_CREATE_PROPERTY_IMAGE",
                    "CAN_DELETE_PROPERTY_IMAGE",
                    "CAN_UPDATE_PROPERTY_PRIMARY_IMAGE",

                    "CAN_VIEW_ALL_ROLES",
                    "CAN_CREATE_ROLE",
                    "CAN_VIEW_ROLE",
                    "CAN_UPDATE_ROLE",
                    "CAN_ENABLE_DISABLE_ROLE",

                    "CAN_VIEW_PAYMENTS",

                    "CAN_VIEW_SETTINGS"
            );

            List<Permissions> newPermissions = permissions.stream()
                    .filter(name -> !repo.existsByPermissionName(name))
                    .map(name -> {
                        Permissions permission = new Permissions();
                        permission.setPermissionName(name);
                        return permission;
                    })
                    .toList();

            repo.saveAll(newPermissions);
        };
    }
}
