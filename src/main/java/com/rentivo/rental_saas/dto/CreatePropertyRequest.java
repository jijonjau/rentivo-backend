package com.rentivo.rental_saas.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CreatePropertyRequest {

    @NotBlank
    private String propertyName;

    @NotNull
    private Integer propertyType;

    @NotNull
    private Long countyId;

    @NotNull
    private Long subCountyId;

    @NotBlank
    private String street;

    private String description;

    @NotNull
    @Min(1)
    private Integer totalUnits;
}