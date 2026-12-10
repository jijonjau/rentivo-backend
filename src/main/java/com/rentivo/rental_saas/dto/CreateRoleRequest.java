package com.rentivo.rental_saas.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

import java.util.Set;

@Data
public class CreateRoleRequest {
    @NotBlank
    private String roleName;
    @NotEmpty
    private Set<Long> permissionIds;
}
