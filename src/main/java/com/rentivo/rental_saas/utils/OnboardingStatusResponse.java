package com.rentivo.rental_saas.utils;

public record OnboardingStatusResponse(
        OnboardingStatus status,
        boolean agencyCreated,
        boolean propertyAdded,
        OnboardingStep nextStep
) {}