package ma.emsi.smartpark.iot.simulator;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * Charges utiles envoyées par les capteurs simulés. JSON écrit à la main : le simulateur n'a besoin que de Paho.
 * Les messages invalides servent au scénario « message invalide » : l'application doit tous les rejeter.
 */
public final class SensorMessages {

    /** Message invalide, avec la raison de rejet attendue dans sensor_rejected_message. */
    public record InvalidMessage(String label, String expectedReason, String topic, String payload) {
    }

    private SensorMessages() {
    }

    /** Mesure valide : {"sensorId":"CAP-0001","occupied":true,"battery":87,"ts":"2026-12-20T17:30:00.123Z"}. */
    public static String status(String sensorCode, boolean occupied, Integer battery, Instant ts) {
        return "{\"sensorId\":\"" + sensorCode + "\",\"occupied\":" + occupied
                + (battery == null ? "" : ",\"battery\":" + battery)
                + ",\"ts\":\"" + ts.truncatedTo(ChronoUnit.MILLIS) + "\"}";
    }

    public static List<InvalidMessage> invalid(SensorDefinition sensor, Instant now) {
        String code = sensor.code();
        String topic = sensor.statusTopic();
        return List.of(
                new InvalidMessage("JSON mal formé", "INVALID_JSON", topic, "{\"sensorId\":\"" + code + "\",\"occupied\":"),
                new InvalidMessage("occupied n'est pas un booléen", "INVALID_JSON", topic,
                        "{\"sensorId\":\"" + code + "\",\"occupied\":\"oui\",\"ts\":\"" + now + "\"}"),
                new InvalidMessage("horodatage dans le futur", "INVALID_TIMESTAMP", topic,
                        status(code, true, 80, now.plusSeconds(3600))),
                new InvalidMessage("horodatage trop ancien", "INVALID_TIMESTAMP", topic,
                        status(code, true, 80, now.minusSeconds(3600))),
                new InvalidMessage("batterie hors 0..100", "OTHER", topic, status(code, true, 150, now)),
                new InvalidMessage("capteur inconnu", "UNKNOWN_SENSOR", topic, status("CAP-INCONNU", true, 80, now)),
                new InvalidMessage("capteur publié sur la place d'un autre", "TOPIC_MISMATCH",
                        SensorTopics.status(sensor.parkingId(), sensor.spotId() + 1_000_000), status(code, true, 80, now)));
    }
}
