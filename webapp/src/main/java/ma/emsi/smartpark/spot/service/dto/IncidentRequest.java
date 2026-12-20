package ma.emsi.smartpark.spot.service.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import ma.emsi.smartpark.common.enums.IncidentType;

/** Déclaration d'un incident par un agent ou un gestionnaire. spotId facultatif. */
public record IncidentRequest(
        @NotNull @Positive Long parkingId,
        @Positive Long spotId,
        @NotNull IncidentType type,
        @NotBlank @Size(max = 500) String description) {
}
