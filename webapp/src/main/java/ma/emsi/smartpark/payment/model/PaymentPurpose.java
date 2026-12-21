package ma.emsi.smartpark.payment.model;

/** Motif du paiement. Mêmes valeurs que dans MySQL. */
public enum PaymentPurpose {
    /** Paiement à la réservation (prix garanti). */
    RESERVATION,
    /** Solde à la sortie (dépassement). */
    EXIT,
    /** Pénalité de non-présentation. */
    NO_SHOW,
    /** Abonnement. */
    SUBSCRIPTION
}
