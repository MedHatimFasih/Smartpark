package ma.emsi.smartpark.common.enums;

/** Types de notifications. Mêmes valeurs que dans MySQL. */
public enum NotificationType {
    RESERVATION_CONFIRMED,
    RESERVATION_REMINDER,
    PAYMENT_SUCCEEDED,
    PAYMENT_FAILED,
    SENSOR_OFFLINE,
    INCONSISTENCY,
    ACCESS_REFUSED,
    HIGH_OCCUPANCY
}
