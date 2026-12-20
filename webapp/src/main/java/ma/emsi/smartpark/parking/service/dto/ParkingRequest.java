package ma.emsi.smartpark.parking.service.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * Création ou modification d'un parking.
 * openingHours : {"MON":["07:00","23:00"], ...} ; jour absent ou liste vide = fermé.
 * version : version lue avant modification (contrôle optimiste), ignorée à la création.
 */
public record ParkingRequest(
        @NotBlank @Size(max = 120) String name,
        @NotBlank @Size(max = 255) String address,
        @NotNull @DecimalMin("-90") @DecimalMax("90") BigDecimal latitude,
        @NotNull @DecimalMin("-180") @DecimalMax("180") BigDecimal longitude,
        Map<String, List<String>> openingHours,
        Integer version) {
}
