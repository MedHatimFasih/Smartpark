package ma.emsi.smartpark.iot.simulator;

import org.eclipse.paho.client.mqttv3.MqttClient;
import org.eclipse.paho.client.mqttv3.MqttException;
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence;

/**
 * Point de départ du simulateur (M4, Idriss).
 * Pour l'instant il vérifie seulement la connexion à Mosquitto.
 * À faire au Sprint 3 : un capteur virtuel par place, un message toutes les 30 s.
 */
public final class SimulatorApp {

    private SimulatorApp() {
    }

    public static void main(String[] args) throws MqttException {
        String broker = System.getenv().getOrDefault("MQTT_URL", "tcp://localhost:1883");
        try (MqttClient client = new MqttClient(broker, "smartpark-simulator", new MemoryPersistence())) {
            client.connect();
            System.out.println("Connexion à Mosquitto réussie : " + broker);
            client.disconnect();
        }
    }
}
