package ma.emsi.smartpark.spot.service.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Clôture d'un incident : commentaire obligatoire. */
public record CloseIncidentRequest(@NotBlank @Size(max = 500) String resolution) {
}
