package ma.emsi.smartpark.contract;

import java.math.BigDecimal;
import ma.emsi.smartpark.contract.dto.PaymentResult;

/**
 * Paiement simulé.
 * Fourni par M8 (Idriss), utilisé par M5, M7.
 */
public interface PaymentService {

    /** Lance un paiement. Une carte de test finissant par 0000 est refusée. */
    PaymentResult charge(long reservationId, BigDecimal amount, String testCardNumber);

    /** Pénalité de non-présentation d'une réservation expirée, payée par son conducteur. */
    PaymentResult chargeNoShow(long reservationId, BigDecimal penalty, String testCardNumber);

    /**
     * Rembourse ce qui reste du prix payé d'une réservation que son conducteur annule. À appeler dans la transaction de
     * l'annulation. Renvoie le montant remboursé, 0 si rien n'était payé.
     */
    BigDecimal refundCancelled(long reservationId);
}
