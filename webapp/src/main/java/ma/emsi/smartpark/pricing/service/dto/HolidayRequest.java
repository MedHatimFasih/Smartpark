package ma.emsi.smartpark.pricing.service.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/** Jour férié à ajouter. */
public record HolidayRequest(@NotNull LocalDate day, @NotBlank @Size(max = 80) String label) {
}
