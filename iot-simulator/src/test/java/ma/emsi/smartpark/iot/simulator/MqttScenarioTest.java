package ma.emsi.smartpark.iot.simulator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.eclipse.paho.client.mqttv3.MqttClient;
import org.eclipse.paho.client.mqttv3.MqttConnectOptions;
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Scénarios joués contre un vrai broker Mosquitto : ce que l'application recevrait.
 * Broker : propriété système smartpark.test.broker (ex. -Dsmartpark.test.broker=tcp://localhost:18830).
 * Sans cette propriété les tests sont ignorés : ils ne publient jamais par erreur sur le broker de l'application.
 */
class MqttScenarioTest {

    private static final SensorDefinition SENSOR = new SensorDefinition("TEST-0001", 900, 9001);

    private SimulatorConfig config;
    private MqttClient observer;
    private final BlockingQueue<String[]> received = new LinkedBlockingQueue<>();

    @BeforeEach
    void setUp() throws Exception {
        String broker = System.getProperty("smartpark.test.broker", "");
        Assumptions.assumeFalse(broker.isBlank(), "Pas de broker de test (-Dsmartpark.test.broker)");
        config = SimulatorConfig.parse(new String[0], Map.of("MQTT_URL", broker));
        // Joue le rôle de l'application : abonnée aux mêmes topics
        observer = new MqttClient(broker, "smartpark-test-observer", new MemoryPersistence());
        MqttConnectOptions options = new MqttConnectOptions();
        options.setCleanSession(true);
        observer.connect(options);
        observer.setCallback(new org.eclipse.paho.client.mqttv3.MqttCallback() {
            @Override
            public void connectionLost(Throwable cause) {
            }

            @Override
            public void messageArrived(String topic, org.eclipse.paho.client.mqttv3.MqttMessage message) {
                received.add(new String[] {topic, new String(message.getPayload(), StandardCharsets.UTF_8)});
            }

            @Override
            public void deliveryComplete(org.eclipse.paho.client.mqttv3.IMqttDeliveryToken token) {
            }
        });
        observer.subscribe(new String[] {"smartpark/+/spots/+/status", "smartpark/sensors/+/availability"}, new int[] {1, 1});
    }

    @AfterEach
    void tearDown() throws Exception {
        if (observer != null && observer.isConnected()) {
            observer.disconnect();
            observer.close();
        }
    }

    @Test
    void placeLibrePuisOccupee() throws Exception {
        VirtualSensor sensor = new VirtualSensor(SENSOR, config);
        sensor.connect();
        assertMessage(SENSOR.availabilityTopic(), "online");
        Scenario.LIBRE.play(sensor, quiet());
        assertTrue(assertMessage(SENSOR.statusTopic(), null).contains("\"occupied\":false"));
        Scenario.OCCUPEE.play(sensor, quiet());
        assertTrue(assertMessage(SENSOR.statusTopic(), null).contains("\"occupied\":true"));
        sensor.close();
    }

    @Test
    void capteurDeconnecteLeBrokerPublieLeTestament() throws Exception {
        VirtualSensor sensor = new VirtualSensor(SENSOR, config);
        sensor.connect();
        assertMessage(SENSOR.availabilityTopic(), "online");
        Scenario.DECONNECTE.play(sensor, quiet());
        // Publié par Mosquitto, pas par le simulateur
        assertMessage(SENSOR.availabilityTopic(), "offline");
        sensor.connect();
        assertMessage(SENSOR.availabilityTopic(), "online");
        sensor.close();
    }

    @Test
    void messagesInvalidesEtDoublon() throws Exception {
        VirtualSensor sensor = new VirtualSensor(SENSOR, config);
        sensor.connect();
        assertMessage(SENSOR.availabilityTopic(), "online");
        Scenario.INVALIDE.play(sensor, quiet());
        List<SensorMessages.InvalidMessage> expected = SensorMessages.invalid(SENSOR, java.time.Instant.now());
        for (SensorMessages.InvalidMessage m : expected) {
            String[] msg = next();
            assertEquals(m.topic(), msg[0], m.label());
        }
        Scenario.DOUBLON.play(sensor, quiet());
        assertEquals(next()[1], next()[1]);
        sensor.close();
    }

    private String assertMessage(String topic, String payload) throws InterruptedException {
        String[] msg = next();
        assertEquals(topic, msg[0]);
        if (payload != null) {
            assertEquals(payload, msg[1]);
        }
        return msg[1];
    }

    private String[] next() throws InterruptedException {
        // Le testament arrive après 1,5 × keepAlive au pire ; une coupure de socket est vue tout de suite
        String[] msg = received.poll(20, TimeUnit.SECONDS);
        assertTrue(msg != null, "Aucun message reçu");
        return msg;
    }

    private static PrintStream quiet() {
        return new PrintStream(new ByteArrayOutputStream(), true, StandardCharsets.UTF_8);
    }
}
