package com.rentivo.rental_saas.entity;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "sub_counties" )
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SubCounties {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String name;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "county_id", nullable = false)
    private Counties county;
}