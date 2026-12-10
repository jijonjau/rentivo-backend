package com.rentivo.rental_saas.common.messaging.event;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class AccountCreatedEvent {
    private Long userId;
    private String email;
    private String temporaryPassword;
}