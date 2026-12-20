package ma.emsi.smartpark.parking.service.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Création ou modification d'une zone. Code unique dans le parking (lettres, chiffres, tiret). */
public record ZoneRequest(
        @NotBlank @Size(max = 20) @Pattern(regexp = "[A-Za-z0-9-]+", message = "lettres, chiffres ou tiret") String code,
        @NotBlank @Size(max = 80) String label,
        @Min(-10) @Max(50) int floor,
        Integer version) {
}
