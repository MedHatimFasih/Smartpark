package ma.emsi.smartpark.payment.service.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/** Souscription : code de la formule ; carte facultative (sinon carte simulée enregistrée). */
public record SubscribeRequest(
        @NotBlank String plan,
        @Pattern(regexp = "[\\d\\s-]{13,23}", message = "Numéro de carte invalide") String cardNumber) {

    /** Sans la carte : un record afficherait sinon le numéro complet dans un journal. */
    @Override
    public String toString() {
        return "SubscribeRequest[plan=" + plan + ", carte masquée]";
    }
}
