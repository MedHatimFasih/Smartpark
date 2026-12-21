package ma.emsi.smartpark.access.service;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Résultat d'un scan accepté. Montants en DH ; durées et montants sont null pour une entrée.
 * due : reste à payer après ce scan. message : réponse du paiement, s'il y en a eu un.
 */
public record PassageResult(Outcome outcome, long reservationId, String parkingName, String spotNumber,
                            LocalDateTime entryTime, LocalDateTime exitTime, Long durationMinutes, Long lateMinutes,
                            BigDecimal price, BigDecimal penalty, BigDecimal finalAmount, BigDecimal due, String message) {

    public enum Outcome {
        ENTRY,
        EXIT,
        /** La sortie n'est pas enregistrée : l'agent encaisse ou laisse sortir, puis revalide. */
        PAYMENT_REQUIRED
    }
}
