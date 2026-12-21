package ma.emsi.smartpark.spot.service.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Motif d'une mise en maintenance ou d'une remise en service. */
public record ReasonRequest(@NotBlank @Size(max = 255) String reason) {
}
