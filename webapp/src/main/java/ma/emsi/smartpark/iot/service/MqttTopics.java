package ma.emsi.smartpark.iot.service;

import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Topics MQTT de SmartPark (mêmes valeurs dans le simulateur, classe SensorTopics).
 * <ul>
 *   <li>{@code smartpark/{parkingId}/spots/{spotId}/status} : mesure d'un capteur, JSON {sensorId, occupied, battery, ts}, QoS 1.</li>
 *   <li>{@code smartpark/sensors/{sensorCode}/availability} : disponibilité du capteur, "online" ou "offline", QoS 1, retenu.
 *       "offline" est le testament (Last Will) du capteur : Mosquitto le publie seul si le capteur se déconnecte sans prévenir.</li>
 * </ul>
 */
public final class MqttTopics {

    /** Abonnement aux mesures de toutes les places. */
    public static final String STATUS_FILTER = "smartpark/+/spots/+/status";
    /** Abonnement à la disponibilité de tous les capteurs. */
    public static final String AVAILABILITY_FILTER = "smartpark/sensors/+/availability";

    public static final String ONLINE = "online";
    public static final String OFFLINE = "offline";

    private static final Pattern AVAILABILITY = Pattern.compile("^smartpark/sensors/([A-Za-z0-9_-]{3,40})/availability$");

    private MqttTopics() {
    }

    public static String status(long parkingId, long spotId) {
        return "smartpark/" + parkingId + "/spots/" + spotId + "/status";
    }

    public static String availability(String sensorCode) {
        return "smartpark/sensors/" + sensorCode + "/availability";
    }

    public static boolean isStatus(String topic) {
        return MqttMessageParser.parseTopic(topic).isPresent();
    }

    /** Code du capteur lu dans un topic de disponibilité, en majuscules. */
    public static Optional<String> availabilitySensor(String topic) {
        if (topic == null) {
            return Optional.empty();
        }
        Matcher m = AVAILABILITY.matcher(topic);
        return m.matches() ? Optional.of(m.group(1).toUpperCase()) : Optional.empty();
    }
}
