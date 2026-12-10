package com.rentivo.rental_saas.dto;

import com.rentivo.rental_saas.utils.PropertyType;
import lombok.*;

import java.time.LocalDateTime;
import java.util.List;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FetchPropertyResponse {

    private Long id;
    private String propertyName;
    private PropertyType propertyType;
    private String county;
    private String subCounty;
    private String street;
    private String description;
    private Integer totalUnits;
    private Integer occupiedUnits;
    private String status;
    private List<PropertyImageResponse> images;
    private LocalDateTime createdAt;
}