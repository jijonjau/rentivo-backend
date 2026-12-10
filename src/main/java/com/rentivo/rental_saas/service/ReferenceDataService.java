package com.rentivo.rental_saas.service;

import com.rentivo.rental_saas.dto.FetchReferenceData;
import com.rentivo.rental_saas.repository.CountiesRepo;
import com.rentivo.rental_saas.repository.SubCountiesRepo;
import com.rentivo.rental_saas.utils.AccountType;
import com.rentivo.rental_saas.utils.ListingStatus;
import com.rentivo.rental_saas.utils.PropertyType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ReferenceDataService {

    private final CountiesRepo countiesRepo;
    private final SubCountiesRepo subCountiesRepo;

    public List<FetchReferenceData> fetchAccountTypes() {
        return Arrays.stream(AccountType.values())
                .filter(type -> type != AccountType.PLATFORM)
                .map(type -> new FetchReferenceData(
                        type.getCode(),
                        type.name()
                ))
                .toList();
    }

    public List<FetchReferenceData> getPropertyTypes() {
        return Arrays.stream(PropertyType.values())
                .map(type -> new FetchReferenceData(
                        type.getCode(),
                        type.name()
                ))
                .toList();
    }

    public List<FetchReferenceData> getListingStatuses() {
        return Arrays.stream(ListingStatus.values())
                .map(status -> new FetchReferenceData(
                        status.getCode(),
                        status.name()
                ))
                .toList();
    }

    public List<FetchReferenceData> fetchCounties() {
        return countiesRepo.findAllByOrderByNameAsc()
                .stream()
                .map(county -> new FetchReferenceData(
                        county.getId(),
                        county.getName()
                ))
                .toList();
    }

    public List<FetchReferenceData> fetchSubCounties(Long countyId) {
        return subCountiesRepo.findByCounty_IdOrderByNameAsc(countyId)
                .stream()
                .map(subCounty -> new FetchReferenceData(
                        subCounty.getId(),
                        subCounty.getName()
                ))
                .toList();
    }
}