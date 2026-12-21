package ma.emsi.smartpark.payment.service.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Paiement d'une réservation par le conducteur (le montant est le prix garanti, lu côté serveur). */
public record PayRequest(
        @NotNull Long reservationId,
        @NotBlank @Pattern(regexp = "[\\d\\s-]{13,23}", message = "Numéro de carte invalide") String cardNumber,
        @NotBlank @Size(max = 80) String cardHolder,
        @NotBlank @Pattern(regexp = "(0[1-9]|1[0-2])/\\d{2}", message = "Date d'expiration au format MM/AA") String cardExpiry) {

    /** Sans la carte : un record afficherait sinon le numéro complet dans un journal. */
    @Override
    public String toString() {
        return "PayRequest[reservationId=" + reservationId + ", carte masquée]";
    }
}
