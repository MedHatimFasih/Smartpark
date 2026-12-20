package ma.emsi.smartpark.common.enums;

/** Origine d'un changement d'état. Mêmes valeurs que dans MySQL. */
public enum StatusSource {
    RESERVATION,
    SENSOR,
    AGENT,
    MANAGER,
    SYSTEM
}
