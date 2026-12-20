package ma.emsi.smartpark.iot.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;

/** Corps des requêtes de l'API capteurs. */
public final class SensorRequests {

    private SensorRequests() {
    }

    /** Enregistrement d'un capteur. */
    public record Register(@NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{3,40}") String code) {
    }

    /** Association à une place. */
    public record Assign(@NotNull @Positive Long spotId) {
    }
}
