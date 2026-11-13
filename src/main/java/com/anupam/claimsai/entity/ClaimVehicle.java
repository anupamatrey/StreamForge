package com.anupam.claimsai.entity;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "claim_vehicle")
@Getter
@Setter
@NoArgsConstructor
public class ClaimVehicle {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false)
    private UUID claimId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private VehicleRole role = VehicleRole.INSURED;

    private String vin;
    private String plateNumber;
    private String plateRegion;
    private String make;
    private String model;
    private Integer modelYear;
    private String color;
    private Integer odometerKm;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private VehicleSource source = VehicleSource.CUSTOMER;

    @Column(nullable = false)
    private boolean verified;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();
}
