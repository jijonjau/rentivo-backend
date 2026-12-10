package com.rentivo.rental_saas.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CreateAgencyRequest {

    @NotBlank
    private String agencyName;

    @NotBlank
    private String registrationNumber;

    @NotBlank
    @Email
    private String email;

    @NotBlank
    private String phoneNumber;

    @NotNull
    private Long countyId;

    @NotNull
    private Long subCountyId;

    private String street;
}