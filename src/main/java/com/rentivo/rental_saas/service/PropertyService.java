package com.rentivo.rental_saas.service;

import com.rentivo.rental_saas.common.exception.ResourceNotFoundException;
import com.rentivo.rental_saas.common.response.PageResponseDto;
import com.rentivo.rental_saas.common.response.PageResponseMapper;
import com.rentivo.rental_saas.common.validation.LocationValidator;
import com.rentivo.rental_saas.config.FileStorageProperties;
import com.rentivo.rental_saas.dto.CreatePropertyRequest;
import com.rentivo.rental_saas.dto.FetchPropertyResponse;
import com.rentivo.rental_saas.dto.PropertyImageResponse;
import com.rentivo.rental_saas.entity.Agencies;
import com.rentivo.rental_saas.entity.Properties;
import com.rentivo.rental_saas.entity.PropertyImages;
import com.rentivo.rental_saas.entity.Users;
import com.rentivo.rental_saas.repository.AgencyRepo;
import com.rentivo.rental_saas.repository.PropertyImagesRepo;
import com.rentivo.rental_saas.repository.PropertyRepo;
import com.rentivo.rental_saas.utils.AccountType;
import com.rentivo.rental_saas.utils.EntityStatus;
import com.rentivo.rental_saas.utils.ListingStatus;
import com.rentivo.rental_saas.utils.PropertyType;
import lombok.RequiredArgsConstructor;
import org.apache.coyote.BadRequestException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class PropertyService {

    private final PropertyRepo propertyRepo;
    private final AgencyRepo agencyRepo;
    private final PropertyImagesRepo propertyImagesRepo;
    private final FileStorageService fileStorageService;
    private final FileStorageProperties properties;
    private final LocationValidator locationValidator;
    @Value("${app.file.upload.property-image-url}" )
    private String propertyImageUrl;
    @Value("${app.file.upload.max-images}" )
    private Integer maxImages;

    // CREATE PROPERTY
    @Transactional
    public void createProperty(
            CreatePropertyRequest request,
            MultipartFile image,
            Users user) throws BadRequestException {

        LocationValidator.LocationData location =
                locationValidator.validateLocation(
                        request.getCountyId(),
                        request.getSubCountyId()
                );

        Properties property = new Properties();

        long imageCount = propertyImagesRepo.countByProperty_Id(property.getId());

        if (imageCount >= maxImages) {
            throw new BadRequestException("Maximum of 5 property images allowed." );
        }

        property.setPropertyName(request.getPropertyName());
        property.setPropertyType(PropertyType.fromCode(request.getPropertyType()));
        property.setCounty(location.county().getName());
        property.setSubCounty(location.subCounty().getName());
        property.setStreet(request.getStreet());
        property.setDescription(request.getDescription());
        property.setTotalUnits(request.getTotalUnits());
        property.setOccupiedUnits(0);
        property.setListingStatus(ListingStatus.PUBLISHED);
        property.setStatus(EntityStatus.ACTIVE);

        assignPropertyOwnership(property, user);

        String uploadedFile = null;

        try {
            Properties savedProperty = propertyRepo.saveAndFlush(property);

            uploadedFile = fileStorageService.storePropertyImage(image);

            PropertyImages propertyImage = new PropertyImages();
            propertyImage.setProperty(savedProperty);
            propertyImage.setImageUrl(uploadedFile);
            propertyImage.setPrimaryImage(true);

            propertyImagesRepo.save(propertyImage);

        } catch (RuntimeException exception) {

            if (uploadedFile != null) {
                fileStorageService.deleteFile(uploadedFile);
            }

            throw exception;
        }
    }

    // FETCH SINGLE PROPERTY - OWNER
    @Transactional(readOnly = true)
    public FetchPropertyResponse fetchProperty(Long propertyId, Users user) {

        Properties property = getProperty(propertyId);

        validatePropertyOwnership(property, user);

        List<PropertyImageResponse> images =
                propertyImagesRepo.findByPropertyIdOrderByPrimaryImageDesc(propertyId)
                        .stream()
                        .map(this::mapToPropertyImageResponse)
                        .toList();

        return mapToFetchPropertyResponse(property, images);
    }

    // BROWSE PUBLIC PROPERTIES
    @Transactional(readOnly = true)
    public PageResponseDto<FetchPropertyResponse> browseProperties(
            PropertyType propertyType,
            String county,
            Pageable pageable) {

        Page<Properties> propertyPage = propertyRepo.findPublicProperties(
                ListingStatus.PUBLISHED,
                EntityStatus.ACTIVE,
                propertyType,
                county,
                pageable
        );

        Map<Long, List<PropertyImageResponse>> imagesMap =
                fetchPropertyImagesMap(propertyPage);

        Page<FetchPropertyResponse> mappedProperties =
                propertyPage.map(property ->
                        mapToFetchPropertyResponse(
                                property,
                                imagesMap.getOrDefault(property.getId(), List.of())
                        )
                );

        return PageResponseMapper.toPageResponse(mappedProperties);
    }

    // FETCH SINGLE PUBLIC PROPERTY
    @Transactional(readOnly = true)
    public FetchPropertyResponse fetchPublicProperty(Long propertyId) {

        Properties property = propertyRepo
                .findByIdAndListingStatusAndStatus(
                        propertyId,
                        ListingStatus.PUBLISHED,
                        EntityStatus.ACTIVE
                )
                .orElseThrow(() ->
                        new ResourceNotFoundException("Property not found" ));

        List<PropertyImageResponse> images =
                propertyImagesRepo.findByPropertyIdOrderByPrimaryImageDesc(propertyId)
                        .stream()
                        .map(this::mapToPropertyImageResponse)
                        .toList();

        return mapToFetchPropertyResponse(property, images);
    }

    // ADMIN - FETCH ALL PROPERTIES
    @Transactional(readOnly = true)
    public PageResponseDto<FetchPropertyResponse> fetchAllProperties(
            ListingStatus listingStatus,
            PropertyType propertyType,
            String county,
            Pageable pageable,
            Users user) {

        validateSuperAdmin(user);

        Page<Properties> propertyPage = propertyRepo.findAllWithFilters(
                listingStatus,
                propertyType,
                county,
                pageable
        );

        Map<Long, List<PropertyImageResponse>> imagesMap =
                fetchPropertyImagesMap(propertyPage);

        Page<FetchPropertyResponse> mappedProperties =
                propertyPage.map(property ->
                        mapToFetchPropertyResponse(
                                property,
                                imagesMap.getOrDefault(property.getId(), List.of())
                        )
                );

        return PageResponseMapper.toPageResponse(mappedProperties);
    }

    // OWNER - FETCH MY PROPERTIES
    @Transactional(readOnly = true)
    public PageResponseDto<FetchPropertyResponse> fetchMyProperties(
            Pageable pageable,
            Users user) {

        Page<Properties> propertyPage = switch (user.getAccountType()) {
            case AGENCY -> {
                if (user.getAgencyId() == null) {
                    throw new ResourceNotFoundException("Agency profile not found" );
                }
                yield propertyRepo.findByAgencyId(user.getAgencyId(), pageable);
            }

            case LANDLORD -> propertyRepo.findByLandlordId(user.getId(), pageable);

            default -> throw new AccessDeniedException(
                    "You are not authorized to access these properties" );
        };

        Map<Long, List<PropertyImageResponse>> imagesMap =
                fetchPropertyImagesMap(propertyPage);

        Page<FetchPropertyResponse> mapped =
                propertyPage.map(property ->
                        mapToFetchPropertyResponse(
                                property,
                                imagesMap.getOrDefault(property.getId(), List.of())
                        )
                );

        return PageResponseMapper.toPageResponse(mapped);
    }

    // UPDATE PROPERTY GENERAL DETAILS
    @Transactional
    public void updateProperty(
            Long propertyId,
            CreatePropertyRequest request,
            Users user) throws BadRequestException {

        Properties property = propertyRepo.findById(propertyId)
                .orElseThrow(() ->
                        new ResourceNotFoundException("Property not found" ));

        validatePropertyOwnership(property, user);

        LocationValidator.LocationData location =
                locationValidator.validateLocation(
                        request.getCountyId(),
                        request.getSubCountyId()
                );

        property.setPropertyName(request.getPropertyName());
        property.setPropertyType(PropertyType.fromCode(request.getPropertyType()));
        property.setCounty(location.county().getName());
        property.setSubCounty(location.subCounty().getName());
        property.setStreet(request.getStreet());
        property.setDescription(request.getDescription());
        property.setTotalUnits(request.getTotalUnits());

        propertyRepo.save(property);
    }

    // SERVE PROPERTY IMAGE
    @Transactional(readOnly = true)
    public Resource fetchPropertyImage(Long imageId) {

        PropertyImages propertyImage = propertyImagesRepo.findById(imageId)
                .orElseThrow(() ->
                        new ResourceNotFoundException("Image not found" ));

        Path uploadDirectory = Paths.get(
                properties.getPropertyImagesPath()
        ).toAbsolutePath().normalize();

        Path imagePath = Paths.get(propertyImage.getImageUrl())
                .toAbsolutePath()
                .normalize();

        // Prevent path traversal / serving files outside upload directory
        if (!imagePath.startsWith(uploadDirectory)) {
            throw new AccessDeniedException("Invalid image path" );
        }

        Resource resource = new FileSystemResource(imagePath);

        if (!resource.exists() || !resource.isReadable()
                || !Files.isRegularFile(imagePath)) {

            throw new ResourceNotFoundException("Image file not found" );
        }

        return resource;
    }

    // ADD PROPERTY IMAGE
    @Transactional
    public void addPropertyImages(
            Long propertyId,
            List<MultipartFile> images,
            Users user) throws BadRequestException {

        Properties property = propertyRepo.findById(propertyId)
                .orElseThrow(() ->
                        new ResourceNotFoundException("Property not found" ));

        // Verify that the logged-in user has access to this property.
        validatePropertyOwnership(property, user);

        if (images == null || images.isEmpty()) {
            throw new BadRequestException("Please select at least one image." );
        }

        long currentCount = propertyImagesRepo.countByProperty_Id(propertyId);

        if (currentCount + images.size() > properties.getMaxImages()) {
            throw new BadRequestException(
                    "Maximum of " + properties.getMaxImages()
                            + " property images allowed." );
        }

        List<String> uploadedFiles = new ArrayList<>();
        List<PropertyImages> propertyImages = new ArrayList<>();

        try {
            for (MultipartFile image : images) {
                String imagePath = fileStorageService.storePropertyImage(image);
                uploadedFiles.add(imagePath);

                PropertyImages propertyImage = new PropertyImages();
                propertyImage.setProperty(property);
                propertyImage.setImageUrl(imagePath);
                propertyImage.setPrimaryImage(false);

                propertyImages.add(propertyImage);
            }

            propertyImagesRepo.saveAllAndFlush(propertyImages);

        } catch (RuntimeException exception) {
            uploadedFiles.forEach(fileStorageService::deleteFile);
            throw exception;
        }
    }

    // DELETE PROPERTY IMAGE
    @Transactional
    public void deletePropertyImage(Long imageId, Users user) throws BadRequestException {

        PropertyImages propertyImage = propertyImagesRepo.findById(imageId)
                .orElseThrow(() ->
                        new ResourceNotFoundException("Image not found" ));

        Properties property = propertyImage.getProperty();

        validatePropertyOwnership(property, user);

        // Prevent deleting the only primary image.
        long imageCount = propertyImagesRepo.countByProperty_Id(property.getId());

        if (propertyImage.isPrimaryImage() && imageCount > 1) {
            throw new BadRequestException(
                    "Set another image as primary before deleting this image." );
        }

        String imagePath = propertyImage.getImageUrl();

        propertyImagesRepo.delete(propertyImage);
        propertyImagesRepo.flush();

        fileStorageService.deleteFile(imagePath);
    }

    // SET PRIMARY PROPERTY IMAGE
    @Transactional
    public void setPrimaryImage(Long imageId, Users user) {

        PropertyImages selectedImage = propertyImagesRepo.findById(imageId)
                .orElseThrow(() ->
                        new ResourceNotFoundException("Image not found" ));

        Properties property = selectedImage.getProperty();

        validatePropertyOwnership(property, user);

        List<PropertyImages> images =
                propertyImagesRepo.findByPropertyIdOrderByPrimaryImageDesc(
                        property.getId()
                );

        for (PropertyImages image : images) {
            image.setPrimaryImage(image.getId().equals(imageId));
        }

        propertyImagesRepo.saveAll(images);
    }

    // HELPER METHODS
    private void assignPropertyOwnership(Properties property, Users user) {

        if (user.getAccountType() == AccountType.AGENCY) {

            if (user.getAgencyId() == null) {
                throw new ResourceNotFoundException(
                        "Create your agency profile first" );
            }

            Agencies agency = agencyRepo.findById(user.getAgencyId())
                    .orElseThrow(() ->
                            new ResourceNotFoundException("Agency not found" ));

            property.setAgency(agency);

        } else if (user.getAccountType() == AccountType.LANDLORD) {

            property.setLandlordId(user.getId());

        } else {

            throw new AccessDeniedException("You cannot create properties" );
        }
    }

    private Properties getProperty(Long propertyId) {

        return propertyRepo.findById(propertyId)
                .orElseThrow(() ->
                        new ResourceNotFoundException("Property not found" ));
    }

    private void validatePropertyOwnership(Properties property, Users user) {

        if (!isPropertyOwner(property, user)) {
            throw new AccessDeniedException(
                    "You cannot access this property" );
        }
    }

    private boolean isPropertyOwner(Properties property, Users user) {

        return switch (user.getAccountType()) {

            case AGENCY -> property.getAgency() != null
                    && user.getAgencyId() != null
                    && property.getAgency().getId()
                    .equals(user.getAgencyId());

            case LANDLORD -> property.getLandlordId() != null
                    && property.getLandlordId().equals(user.getId());

            default -> false;
        };
    }

    private void validateSuperAdmin(Users user) {

        if (!"SUPER_ADMIN".equals(user.getRole().getRoleName())) {
            throw new AccessDeniedException(
                    "Only super admins can perform this action" );
        }
    }

    private Map<Long, List<PropertyImageResponse>> fetchPropertyImagesMap(
            Page<Properties> propertyPage) {

        List<Long> propertyIds = propertyPage.getContent()
                .stream()
                .map(Properties::getId)
                .toList();

        if (propertyIds.isEmpty()) {
            return Map.of();
        }

        return propertyImagesRepo.findByPropertyIds(propertyIds)
                .stream()
                .collect(Collectors.groupingBy(
                        image -> image.getProperty().getId(),
                        Collectors.mapping(
                                this::mapToPropertyImageResponse,
                                Collectors.toList()
                        )
                ));
    }

    private PropertyImageResponse mapToPropertyImageResponse(
            PropertyImages image) {

        return PropertyImageResponse.builder()
                .id(image.getId())
                .imageUrl(propertyImageUrl + image.getId())
                .primaryImage(image.isPrimaryImage())
                .build();
    }

    private FetchPropertyResponse mapToFetchPropertyResponse(
            Properties property,
            List<PropertyImageResponse> images) {

        return FetchPropertyResponse.builder()
                .id(property.getId())
                .propertyName(property.getPropertyName())
                .propertyType(property.getPropertyType())
                .county(property.getCounty())
                .subCounty(property.getSubCounty())
                .street(property.getStreet())
                .county(property.getCounty())
                .description(property.getDescription())
                .totalUnits(property.getTotalUnits())
                .occupiedUnits(property.getOccupiedUnits())
                .status(property.getStatus().name())
                .images(images)
                .createdAt(property.getCreatedAt())
                .build();
    }
}
