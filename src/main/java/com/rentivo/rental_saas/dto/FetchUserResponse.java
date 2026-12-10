package com.rentivo.rental_saas.dto;

import com.rentivo.rental_saas.utils.AccountType;
import com.rentivo.rental_saas.utils.OnboardingStatusResponse;

import java.time.LocalDateTime;
import java.util.Set;

public record FetchUserResponse(
        Long id,
        String firstName,
        String lastName,
        String email,
        String phoneNumber,
        AccountType accountType,
        String role,
        OnboardingStatusResponse onboardingStatus,
        boolean verified,
        String status,
        Set<String> permissions,
        boolean acceptTerms,
        LocalDateTime createdAt,
        Long createdBy,
        LocalDateTime updatedAt
) {}