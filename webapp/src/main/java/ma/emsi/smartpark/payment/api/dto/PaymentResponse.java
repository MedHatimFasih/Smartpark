package ma.emsi.smartpark.payment.api.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import ma.emsi.smartpark.common.enums.PaymentStatus;
import ma.emsi.smartpark.payment.model.Payment;
import ma.emsi.smartpark.payment.model.PaymentPurpose;
import ma.emsi.smartpark.payment.model.PaymentType;

/** Ligne de paiement renvoyée par l'API (jamais le numéro de carte complet). */
public record PaymentResponse(long id, Long reservationId, Long subscriptionId, Long parentPaymentId, PaymentType type,
                              PaymentPurpose purpose, PaymentStatus status, BigDecimal amount, int attempt,
                              String transactionRef, String cardLast4, String failureReason, String reason,
                              LocalDateTime createdAt, LocalDateTime processedAt, Long driverId, Long parkingId) {

    public static PaymentResponse of(Payment p) {
        return of(p, null, null);
    }

    public static PaymentResponse of(Payment p, Long driverId, Long parkingId) {
        return new PaymentResponse(p.getId(), p.getReservationId(), p.getSubscriptionId(), p.getParentPaymentId(), p.getType(),
                p.getPurpose(), p.getStatus(), p.getAmount(), p.getAttempt(), p.getTransactionRef(), p.getCardLast4(),
                p.getFailureReason(), p.getReason(), p.getCreatedAt(), p.getProcessedAt(), driverId, parkingId);
    }
}
