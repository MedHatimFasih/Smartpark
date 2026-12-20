package ma.emsi.smartpark.spot.service.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import ma.emsi.smartpark.common.enums.SpotCategory;

/** Création (zoneId obligatoire) ou modification d'une place. */
public record SpotRequest(
        @Positive Long zoneId,
        @NotBlank @Size(max = 10) @Pattern(regexp = "[A-Za-z0-9-]+", message = "lettres, chiffres ou tiret") String number,
        @NotNull SpotCategory category,
        @Min(0) @Max(5000) int walkingMeters,
        Integer version) {
}
