package ma.emsi.smartpark.iot.simulator;

import java.io.PrintStream;
import java.time.Instant;
import java.util.Arrays;
import java.util.Optional;
import org.eclipse.paho.client.mqttv3.MqttException;

/**
 * Scénarios de test d'un capteur, joués aussi bien en une commande (scenario libre CAP-0001)
 * que depuis la console du mode run. Résultat attendu côté application entre parenthèses.
 */
public enum Scenario {

    /** Place libre : mesure occupied=false (acceptée, aucun incident). */
    LIBRE("libre", "la place est libre"),
    /** Place occupée : mesure occupied=true (acceptée ; incident d'incohérence si la place est LIBRE ou INDISPONIBLE). */
    OCCUPEE("occupee", "un véhicule est sur la place"),
    /** Capteur déconnecté : coupure sans DISCONNECT, Mosquitto publie le testament "offline" (capteur OFFLINE, incident SENSOR_OFFLINE). */
    DECONNECTE("deconnecte", "panne du capteur, coupure réseau"),
    /** Messages invalides : chacun est rejeté et journalisé avec sa raison. */
    INVALIDE("invalide", "messages invalides"),
    /** Même message deux fois : le second est ignoré (DUPLICATE). */
    DOUBLON("doublon", "message reçu deux fois"),
    /** 7 changements en quelques secondes : incident SENSOR_ANOMALY (plus de 5 par minute). */
    REBOND("rebond", "capteur qui oscille");

    private final String command;
    private final String description;

    Scenario(String command, String description) {
        this.command = command;
        this.description = description;
    }

    public String command() {
        return command;
    }

    public String description() {
        return description;
    }

    public static Optional<Scenario> of(String command) {
        return Arrays.stream(values()).filter(s -> s.command.equalsIgnoreCase(command)).findFirst();
    }

    /** Joue le scénario sur un capteur connecté. */
    public void play(VirtualSensor sensor, PrintStream out) throws MqttException, InterruptedException {
        String code = sensor.definition().code();
        switch (this) {
            case LIBRE -> out.println(code + " libre      → " + sensor.set(false));
            case OCCUPEE -> out.println(code + " occupée    → " + sensor.set(true));
            case DECONNECTE -> {
                sensor.cut();
                out.println(code + " coupé sans déconnexion : Mosquitto va publier \"offline\" sur "
                        + sensor.definition().availabilityTopic());
            }
            case INVALIDE -> {
                for (SensorMessages.InvalidMessage m : SensorMessages.invalid(sensor.definition(), Instant.now())) {
                    sensor.publishRaw(m.topic(), m.payload());
                    out.println(code + " invalide   → " + m.label() + " (attendu : " + m.expectedReason() + ")");
                }
            }
            case DOUBLON -> out.println(code + " doublon    → 2 × " + sensor.duplicate());
            case REBOND -> {
                for (int i = 0; i < 7; i++) {
                    // Plus d'une seconde entre deux messages : l'application garde les horodatages à la seconde
                    out.println(code + " rebond " + (i + 1) + "/7 → " + sensor.set(!sensor.isOccupied()));
                    Thread.sleep(1100);
                }
            }
        }
    }
}
