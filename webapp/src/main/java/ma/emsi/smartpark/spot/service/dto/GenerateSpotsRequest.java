package ma.emsi.smartpark.spot.service.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import ma.emsi.smartpark.common.enums.SpotCategory;

/** Création en série : prefix01, prefix02... */
public record GenerateSpotsRequest(
        @NotNull @Positive Long zoneId,
        @NotBlank @Size(max = 6) @Pattern(regexp = "[A-Za-z0-9-]+", message = "lettres, chiffres ou tiret") String prefix,
        @Min(1) @Max(200) int count,
        @NotNull SpotCategory category) {
}
