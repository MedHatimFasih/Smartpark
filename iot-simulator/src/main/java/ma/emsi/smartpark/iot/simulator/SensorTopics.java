package ma.emsi.smartpark.iot.simulator;

/**
 * Topics MQTT de SmartPark, mêmes valeurs que la classe MqttTopics de l'application (M4).
 * Mesure : smartpark/{parkingId}/spots/{spotId}/status, JSON {sensorId, occupied, battery, ts}, QoS 1.
 * Disponibilité : smartpark/sensors/{code}/availability, "online" ou "offline" (testament), QoS 1, retenu.
 */
public final class SensorTopics {

    public static final int QOS = 1;
    public static final String ONLINE = "online";
    public static final String OFFLINE = "offline";

    private SensorTopics() {
    }

    public static String status(long parkingId, long spotId) {
        return "smartpark/" + parkingId + "/spots/" + spotId + "/status";
    }

    public static String availability(String sensorCode) {
        return "smartpark/sensors/" + sensorCode + "/availability";
    }
}
