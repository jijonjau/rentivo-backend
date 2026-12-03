package com.rentivo.rental_saas.controller;

import com.rentivo.rental_saas.common.response.ApiResponse;
import com.rentivo.rental_saas.dto.CreatePropertyRequest;
import com.rentivo.rental_saas.dto.FetchPropertyResponse;
import com.rentivo.rental_saas.entity.Users;
import com.rentivo.rental_saas.service.FileStorageService;
import com.rentivo.rental_saas.service.PropertyService;
import com.rentivo.rental_saas.utils.ListingStatus;
import com.rentivo.rental_saas.utils.PropertyType;
import jakarta.validation.Valid;
import lombok.AllArgsConstructor;
import org.apache.coyote.BadRequestException;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api/v1/properties" )
@AllArgsConstructor
public class PropertyController {

    private final PropertyService propertyService;
    private final FileStorageService fileStorageService;

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<?> createProperty(
            @Valid @RequestPart("property" ) CreatePropertyRequest request,
//            @RequestPart("images") List<MultipartFile> images,
            @RequestPart("image" ) MultipartFile image,
            Authentication authentication) throws BadRequestException {

        Users user = (Users) authentication.getPrincipal();

        propertyService.createProperty(request, image, user);

        return ResponseEntity.status(HttpStatus.CREATED).body(
                ApiResponse.success(201, "Property created successfully", null)
        );
    }

    @GetMapping("/{propertyId}" )
    public ResponseEntity<?> fetchProperty(
            @PathVariable Long propertyId,
            Authentication authentication) {

        Users user = (Users) authentication.getPrincipal();

        FetchPropertyResponse response =
                propertyService.fetchProperty(propertyId, user);

        return ResponseEntity.ok(
                ApiResponse.success(200, "Property fetched successfully", response)
        );
    }

    @GetMapping("/public" )
    public ResponseEntity<?> browseProperties(
            @RequestParam(required = false) Integer propertyType,
            @RequestParam(required = false) String county,
            @RequestParam(defaultValue = "0" ) int pageNumber,
            @RequestParam(defaultValue = "10" ) int size
    ) {

        PropertyType type = propertyType != null
                ? PropertyType.fromCode(propertyType)
                : null;

        PageRequest pageRequest = PageRequest.of(pageNumber, size);

        return ResponseEntity.ok(ApiResponse.success(
                200,
                "Properties fetched successfully",
                propertyService.browseProperties(type, county, pageRequest)
        ));
    }

    @GetMapping("/public/{propertyId}" )
    public ResponseEntity<?> fetchPublicProperty(
            @PathVariable Long propertyId) {

        FetchPropertyResponse response =
                propertyService.fetchPublicProperty(propertyId);

        return ResponseEntity.ok(ApiResponse.success(
                200,
                "Property details fetched successfully",
                response
        ));
    }

    @GetMapping("/platform" )
    public ResponseEntity<?> fetchAllProperties(
            @RequestParam(required = false) Integer listingStatus,
            @RequestParam(required = false) Integer propertyType,
            @RequestParam(required = false) String county,
            @RequestParam(defaultValue = "0" ) int pageNumber,
            @RequestParam(defaultValue = "10" ) int size,
            Authentication authentication
    ) {

        Users user = (Users) authentication.getPrincipal();

        ListingStatus status = listingStatus != null
                ? ListingStatus.fromCode(listingStatus)
                : null;

        PropertyType type = propertyType != null
                ? PropertyType.fromCode(propertyType)
                : null;

        PageRequest pageRequest = PageRequest.of(pageNumber, size);

        return ResponseEntity.ok(ApiResponse.success(
                200,
                "Properties fetched successfully",
                propertyService.fetchAllProperties(
                        status, type, county, pageRequest, user
                )
        ));
    }

    @GetMapping("/my-properties" )
    public ResponseEntity<?> fetchMyProperties(
            @RequestParam(defaultValue = "0" ) int pageNumber,
            @RequestParam(defaultValue = "10" ) int size,
            Authentication authentication) {

        Users user = (Users) authentication.getPrincipal();

        PageRequest pageRequest = PageRequest.of(pageNumber, size);

        return ResponseEntity.ok(
                ApiResponse.success(
                        200,
                        "Properties fetched successfully",
                        propertyService.fetchMyProperties(pageRequest, user)
                )
        );
    }

    @PutMapping("/{propertyId}" )
    public ResponseEntity<?> updateProperty(
            @PathVariable Long propertyId,
            @Valid @RequestBody CreatePropertyRequest request,
            Authentication authentication) throws BadRequestException {

        Users user = (Users) authentication.getPrincipal();

        propertyService.updateProperty(
                propertyId,
                request,
                user
        );

        return ResponseEntity.ok(
                ApiResponse.success(200, "Property updated successfully", null)
        );
    }

    @GetMapping("/public/images/{imageId}" )
    public ResponseEntity<Resource> fetchPropertyImage(
            @PathVariable Long imageId) {

        Resource image = propertyService.fetchPropertyImage(imageId);

        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(
                        fileStorageService.detectContentType(image)))
                .body(image);
    }

    @PostMapping(
            value = "/{propertyId}/images",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE
    )
    public ResponseEntity<?> addPropertyImages(
            @PathVariable Long propertyId,
            @RequestPart("images" ) List<MultipartFile> images,
            Authentication authentication) throws BadRequestException {

        Users user = (Users) authentication.getPrincipal();

        propertyService.addPropertyImages(
                propertyId,
                images,
                user
        );

        return ResponseEntity.ok(
                ApiResponse.success(200, "Property images added successfully", null)
        );
    }

    @DeleteMapping("/images/{imageId}" )
    public ResponseEntity<?> deletePropertyImage(
            @PathVariable Long imageId,
            Authentication authentication) throws BadRequestException {

        Users user = (Users) authentication.getPrincipal();

        propertyService.deletePropertyImage(imageId, user);

        return ResponseEntity.ok(
                ApiResponse.success(200, "Property image deleted successfully", null)
        );
    }

    @PatchMapping("/images/{imageId}/primary" )
    public ResponseEntity<?> setPrimaryImage(
            @PathVariable Long imageId,
            Authentication authentication) {

        Users user = (Users) authentication.getPrincipal();

        propertyService.setPrimaryImage(imageId, user);

        return ResponseEntity.ok(
                ApiResponse.success(200, "Primary image updated successfully", null)
        );
    }
}