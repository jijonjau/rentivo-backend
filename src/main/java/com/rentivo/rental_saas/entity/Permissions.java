package com.rentivo.rental_saas.entity;

import com.rentivo.rental_saas.utils.AccountType;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;
import java.util.Set;

@Entity
@Table(uniqueConstraints = @UniqueConstraint(columnNames = "permission_name"))
@Builder
@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
public class Permissions {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 50)
    private String permissionName;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(
            name = "permission_account_types",
            joinColumns = @JoinColumn(name = "permission_id")
    )
    @Enumerated(EnumType.STRING)
    @Column(name = "account_type")
    private Set<AccountType> allowedAccountTypes;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;
    @UpdateTimestamp
    private LocalDateTime updatedAt;
}
