package ma.emsi.smartpark.payment.service;

import jakarta.enterprise.context.ApplicationScoped;
import java.math.BigDecimal;
import java.util.Locale;
import java.util.UUID;

/**
 * ENVIRONNEMENT DE DÉVELOPPEMENT : aucune banque n'est contactée, aucune somme n'est débitée.
 * Passerelle simulée du cahier des charges : toute carte de test finissant par 0000 est refusée,
 * les autres sont acceptées. Le numéro complet n'est jamais conservé.
 */
@ApplicationScoped
public class SimulatedPaymentGateway implements PaymentGateway {

    /** Carte utilisée quand le conducteur souscrit sans saisir de carte (carte simulée enregistrée). */
    public static final String DEFAULT_TEST_CARD = "4242424242424242";

    @Override
    public Response authorize(String cardNumber, BigDecimal amount) {
        String digits = CardRules.digits(cardNumber);
        String ref = "SIM-" + UUID.randomUUID().toString().replace("-", "").substring(0, 20).toUpperCase(Locale.ROOT);
        if (!CardRules.isWellFormed(digits)) {
            return new Response(false, ref, "Numéro de carte invalide");
        }
        if (digits.endsWith("0000")) {
            return new Response(false, ref, "Paiement refusé par le simulateur (carte de test se terminant par 0000)");
        }
        if (amount == null || amount.signum() <= 0) {
            return new Response(false, ref, "Montant invalide");
        }
        return new Response(true, ref, "Paiement accepté");
    }
}
