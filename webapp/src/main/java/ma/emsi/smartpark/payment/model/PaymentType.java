package ma.emsi.smartpark.payment.model;

/** Ligne de paiement : débit (CHARGE) ou remboursement (REFUND). Mêmes valeurs que dans MySQL. */
public enum PaymentType {
    CHARGE,
    REFUND
}
