package com.rentivo.rental_saas.controller;

import com.rentivo.rental_saas.common.response.ApiResponse;
import com.rentivo.rental_saas.common.response.PageResponseDto;
import com.rentivo.rental_saas.dto.CreateUserRequest;
import com.rentivo.rental_saas.dto.FetchUserResponse;
import com.rentivo.rental_saas.dto.UpdateStatusRequest;
import com.rentivo.rental_saas.entity.Users;
import com.rentivo.rental_saas.service.UserManagementService;
import com.rentivo.rental_saas.utils.EntityStatus;
import jakarta.validation.Valid;
import lombok.AllArgsConstructor;
import org.apache.coyote.BadRequestException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/users")
@AllArgsConstructor
public class UserManagementController {

    private final UserManagementService userManagementService;

    @GetMapping("/me")
    public ResponseEntity<?> fetchCurrentUser(
            Authentication authentication
    ) {
        Users user = (Users) authentication.getPrincipal();

        return ResponseEntity.ok(ApiResponse.success(
                200,
                "User details fetched successfully",
                userManagementService.fetchCurrentUser(user.getId())
        ));
    }

    @GetMapping("/{userId}")
    public ResponseEntity<?> fetchUser(
            @PathVariable Long userId,
            Authentication authentication) {

        Users user = (Users) authentication.getPrincipal();

        return ResponseEntity.ok(ApiResponse.success(
                200,
                "User details fetched successfully",
                userManagementService.fetchUserDetails(userId, user)
        ));
    }

    @PostMapping
    public ResponseEntity<?> createUser(
            @Valid @RequestBody CreateUserRequest request,
            Authentication authentication
    ) {
        Users user = (Users) authentication.getPrincipal();

        userManagementService.createUser(request, user);

        return ResponseEntity.status(HttpStatus.CREATED).body(
                ApiResponse.success(
                        201,
                        "User created successfully",
                        null
                )
        );
    }

    @GetMapping
    public ResponseEntity<?> fetchAllUsers(
            @RequestParam(required = false) EntityStatus status,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int pageNumber,
            @RequestParam(defaultValue = "10") int size,
            Authentication authentication
    ) {
        Users user = (Users) authentication.getPrincipal();

        Pageable pageable = PageRequest.of(
                pageNumber,
                size,
                Sort.by(Sort.Direction.DESC, "createdAt")
        );

        PageResponseDto<FetchUserResponse> response =
                userManagementService.fetchAllUsers(status, search, pageable, user);

        return ResponseEntity.ok(
                ApiResponse.success(200, "Users fetched successfully", response)
        );
    }

    @PutMapping("/{id}")
    public ResponseEntity<?> updateUser(
            @PathVariable Long id,
            @Valid @RequestBody CreateUserRequest request,
            Authentication authentication
    ) {
        Users user = (Users) authentication.getPrincipal();

        userManagementService.updateUser(id, request, user);

        return ResponseEntity.ok(
                ApiResponse.success(200, "User updated successfully", null)
        );
    }

    @PatchMapping("/{id}/status")
    public ResponseEntity<?> updateUserStatus(
            @PathVariable Long id,
            @Valid @RequestBody UpdateStatusRequest request,
            Authentication authentication
    ) throws BadRequestException {
        Users user = (Users) authentication.getPrincipal();

        userManagementService.updateUserStatus(id, request, user);

        return ResponseEntity.ok(
                ApiResponse.success(200, "User status updated successfully", null)
        );
    }
}