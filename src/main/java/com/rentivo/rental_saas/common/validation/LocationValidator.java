package com.rentivo.rental_saas.common.validation;

import com.rentivo.rental_saas.common.exception.ResourceNotFoundException;
import com.rentivo.rental_saas.entity.Counties;
import com.rentivo.rental_saas.entity.SubCounties;
import com.rentivo.rental_saas.repository.CountiesRepo;
import com.rentivo.rental_saas.repository.SubCountiesRepo;
import lombok.RequiredArgsConstructor;
import org.apache.coyote.BadRequestException;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class LocationValidator {

    private final CountiesRepo countiesRepo;
    private final SubCountiesRepo subCountiesRepo;

    public LocationData validateLocation(Long countyId, Long subCountyId) throws BadRequestException {

        Counties county = countiesRepo.findById(countyId)
                .orElseThrow(() ->
                        new ResourceNotFoundException("County not found" ));

        SubCounties subCounty = subCountiesRepo.findById(subCountyId)
                .orElseThrow(() ->
                        new ResourceNotFoundException("Sub-county not found" ));

        if (!subCounty.getCounty().getId().equals(county.getId())) {
            throw new BadRequestException(
                    "Invalid sub-county for the selected county"
            );
        }

        return new LocationData(county, subCounty);
    }

    public record LocationData(
            Counties county,
            SubCounties subCounty
    ) {
    }
}