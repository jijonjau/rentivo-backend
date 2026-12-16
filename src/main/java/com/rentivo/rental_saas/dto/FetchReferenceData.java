package com.rentivo.rental_saas.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@AllArgsConstructor
public class FetchReferenceData {
    private Long value;
    private String label;
}