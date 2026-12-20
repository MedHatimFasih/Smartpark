package ma.emsi.smartpark.parking.service.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import ma.emsi.smartpark.parking.model.StaffRole;

/** Affectation d'un gestionnaire ou d'un agent à un parking. */
public record StaffRequest(
        @NotNull @Positive Long userId,
        @NotNull StaffRole staffRole) {
}
