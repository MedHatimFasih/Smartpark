package ma.emsi.smartpark.common.enums;

/** Statuts d'un paiement. Mêmes valeurs que dans MySQL. */
public enum PaymentStatus {
    PENDING,
    SUCCEEDED,
    FAILED,
    REFUNDED
}
