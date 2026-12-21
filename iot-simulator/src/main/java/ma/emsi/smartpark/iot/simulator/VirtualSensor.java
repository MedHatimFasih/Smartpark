package ma.emsi.smartpark.iot.simulator;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.concurrent.ThreadLocalRandom;
import org.eclipse.paho.client.mqttv3.MqttClient;
import org.eclipse.paho.client.mqttv3.MqttConnectOptions;
import org.eclipse.paho.client.mqttv3.MqttException;
import org.eclipse.paho.client.mqttv3.MqttMessage;
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence;

/**
 * Capteur virtuel : une connexion MQTT à lui, comme un vrai capteur, avec un testament (Last Will)
 * "offline" retenu sur smartpark/sensors/{code}/availability. Si le capteur disparaît sans se déconnecter
 * (panne, coupure réseau, {@link #cut()}), Mosquitto publie ce testament et l'application le passe hors ligne.
 */
public class VirtualSensor {

    private final SensorDefinition definition;
    private final MqttConnectOptions options;
    private final MqttClient client;
    private boolean occupied;
    private int battery;
    private int sent;

    public VirtualSensor(SensorDefinition definition, SimulatorConfig config) throws MqttException {
        this.definition = definition;
        this.client = new MqttClient(config.broker(), "smartpark-sim-" + definition.code() + "-"
                + Integer.toHexString(ThreadLocalRandom.current().nextInt()), new MemoryPersistence());
        this.options = new MqttConnectOptions();
        options.setCleanSession(true);
        options.setConnectionTimeout(5);
        // Le broker déclare le capteur perdu après 1,5 × keepAlive sans nouvelles : 15 s ici
        options.setKeepAliveInterval(10);
        options.setAutomaticReconnect(false);
        options.setWill(definition.availabilityTopic(), SensorTopics.OFFLINE.getBytes(StandardCharsets.UTF_8),
                SensorTopics.QOS, true);
        if (!config.username().isEmpty()) {
            options.setUserName(config.username());
            options.setPassword(config.password().toCharArray());
        }
        this.battery = ThreadLocalRandom.current().nextInt(60, 101);
    }

    /** Connexion puis annonce "online" (retenue). */
    public void connect() throws MqttException {
        if (!client.isConnected()) {
            client.connect(options);
        }
        publish(definition.availabilityTopic(), SensorTopics.ONLINE, true);
    }

    /** Envoie l'état courant (signal de vie). La batterie baisse de 1 % tous les 20 messages. */
    public String heartbeat() throws MqttException {
        if (++sent % 20 == 0 && battery > 5) {
            battery--;
        }
        String payload = SensorMessages.status(definition.code(), occupied, battery, Instant.now());
        publish(definition.statusTopic(), payload, false);
        return payload;
    }

    /** Change l'état puis l'envoie aussitôt. */
    public String set(boolean occupied) throws MqttException {
        this.occupied = occupied;
        return heartbeat();
    }

    /** Envoie deux fois exactement le même message (QoS 1 peut le faire). */
    public String duplicate() throws MqttException {
        String payload = SensorMessages.status(definition.code(), occupied, battery, Instant.now());
        publish(definition.statusTopic(), payload, false);
        publish(definition.statusTopic(), payload, false);
        return payload;
    }

    /** Message quelconque sur un topic quelconque (messages invalides). */
    public void publishRaw(String topic, String payload) throws MqttException {
        publish(topic, payload, false);
    }

    /** Arrêt propre : efface le message retenu (pas de testament, pas d'alerte immédiate). */
    public void disconnect() {
        try {
            if (client.isConnected()) {
                publish(definition.availabilityTopic(), "", true);
                client.disconnect(2000);
            }
        } catch (MqttException e) {
            // Déjà coupé
        }
    }

    /** Panne simulée : coupure sans paquet DISCONNECT, Mosquitto publie le testament "offline". */
    public void cut() throws MqttException {
        if (client.isConnected()) {
            client.disconnectForcibly(0, 1000, false);
        }
    }

    public void close() {
        disconnect();
        try {
            client.close(true);
        } catch (MqttException e) {
            // Rien à faire
        }
    }

    public boolean isConnected() {
        return client.isConnected();
    }

    public SensorDefinition definition() {
        return definition;
    }

    public boolean isOccupied() {
        return occupied;
    }

    public int battery() {
        return battery;
    }

    private void publish(String topic, String payload, boolean retained) throws MqttException {
        MqttMessage message = new MqttMessage(payload.getBytes(StandardCharsets.UTF_8));
        message.setQos(SensorTopics.QOS);
        message.setRetained(retained);
        client.publish(topic, message);
    }
}
