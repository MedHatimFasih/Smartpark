package ma.emsi.smartpark.contract.dto;

import ma.emsi.smartpark.common.enums.PaymentStatus;

/** Résultat d'un paiement simulé. */
public record PaymentResult(
        long paymentId,
        PaymentStatus status,
        String message) {
}
