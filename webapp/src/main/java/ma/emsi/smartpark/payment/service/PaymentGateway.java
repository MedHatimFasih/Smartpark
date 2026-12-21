package ma.emsi.smartpark.payment.service;

import java.math.BigDecimal;

/**
 * Passerelle de paiement. Le projet n'utilise que la passerelle simulée (aucun vrai paiement) ;
 * une vraie passerelle implémenterait cette même interface.
 */
public interface PaymentGateway {

    /** Demande d'autorisation d'un débit. Ne lève pas d'exception pour un refus : approved vaut false. */
    Response authorize(String cardNumber, BigDecimal amount);

    /** Réponse de la passerelle. transactionRef est toujours renseignée (unique). */
    record Response(boolean approved, String transactionRef, String message) {
    }
}
