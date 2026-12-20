package ma.emsi.smartpark.common.enums;

/** Types d'incidents. Mêmes valeurs que dans MySQL. */
public enum IncidentType {
    SENSOR_OFFLINE,
    INCONSISTENCY,
    UNAUTHORIZED_ACCESS,
    SENSOR_ANOMALY,
    OTHER
}
