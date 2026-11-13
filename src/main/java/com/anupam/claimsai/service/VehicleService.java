package com.anupam.claimsai.service;

import java.util.Locale;
import java.util.UUID;

import com.anupam.claimsai.ai.VehicleIdentifiers;
import com.anupam.claimsai.entity.ClaimVehicle;
import com.anupam.claimsai.entity.VehicleSource;
import com.anupam.claimsai.repository.ClaimVehicleRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class VehicleService {

    private final ClaimVehicleRepository vehicles;

    public VehicleService(ClaimVehicleRepository vehicles) {
        this.vehicles = vehicles;
    }

    /** Fills blank identifiers on the claim's insured vehicle (creating it if needed); never overwrites. */
    @Transactional
    public UUID applyIdentifiers(UUID claimId, VehicleIdentifiers ids) {
        ClaimVehicle vehicle = insured(claimId);
        if (vehicle == null) {
            vehicle = new ClaimVehicle();
            vehicle.setClaimId(claimId);
            vehicle.setSource(VehicleSource.IMAGE_OCR);
        }
        if (vehicle.getVin() == null && ids.vin() != null) {
            vehicle.setVin(ids.vin().toUpperCase(Locale.ROOT));
        }
        if (vehicle.getPlateNumber() == null && ids.plateNumber() != null) {
            vehicle.setPlateNumber(ids.plateNumber().toUpperCase(Locale.ROOT));
        }
        if (vehicle.getOdometerKm() == null && ids.odometerKm() != null) {
            vehicle.setOdometerKm(ids.odometerKm());
        }
        return vehicles.save(vehicle).getId();
    }

    @Transactional(readOnly = true)
    public UUID insuredVehicleId(UUID claimId) {
        ClaimVehicle vehicle = insured(claimId);
        return vehicle == null ? null : vehicle.getId();
    }

    private ClaimVehicle insured(UUID claimId) {
        return vehicles.findByClaimId(claimId).stream()
                .filter(v -> v.getRole() == com.anupam.claimsai.entity.VehicleRole.INSURED)
                .findFirst().orElse(null);
    }
}
