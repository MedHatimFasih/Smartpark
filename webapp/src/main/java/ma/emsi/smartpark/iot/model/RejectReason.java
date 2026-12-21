package ma.emsi.smartpark.iot.model;

/** Motif de rejet d'un message MQTT. Mêmes valeurs que sensor_rejected_message.reason. */
public enum RejectReason {
    UNKNOWN_SENSOR,
    INVALID_JSON,
    INVALID_TIMESTAMP,
    TOPIC_MISMATCH,
    /** Même capteur, même horodatage, même valeur : message déjà reçu (QoS 1 = au moins une fois). */
    DUPLICATE,
    /** Message trop long, batterie hors 0..100, place désactivée. */
    OTHER
}
