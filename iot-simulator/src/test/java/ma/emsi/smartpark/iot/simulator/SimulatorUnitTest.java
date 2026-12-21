package ma.emsi.smartpark.iot.simulator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.StringReader;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Fichier des capteurs, messages et options du simulateur. */
class SimulatorUnitTest {

    @Test
    void fichierDesCapteurs() throws IOException {
        List<SensorDefinition> list = SensorDefinition.parse(new StringReader("""
                # commentaire
                cap-0001;2;1

                CAP-0002,2,2
                """));
        assertEquals(2, list.size());
        assertEquals("CAP-0001", list.get(0).code());
        assertEquals("smartpark/2/spots/1/status", list.get(0).statusTopic());
        assertEquals("smartpark/sensors/CAP-0002/availability", list.get(1).availabilityTopic());

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> SensorDefinition.parse(new StringReader("CAP-0001;2\n")));
        assertTrue(e.getMessage().startsWith("Ligne 1"));
    }

    @Test
    void messageValide() {
        assertEquals("{\"sensorId\":\"CAP-0001\",\"occupied\":true,\"battery\":87,\"ts\":\"2026-12-20T17:30:00.123Z\"}",
                SensorMessages.status("CAP-0001", true, 87, Instant.parse("2026-12-20T17:30:00.123456Z")));
    }

    @Test
    void messagesInvalides() {
        SensorDefinition sensor = new SensorDefinition("CAP-0001", 2, 1);
        List<SensorMessages.InvalidMessage> messages = SensorMessages.invalid(sensor, Instant.now());
        assertEquals(7, messages.size());
        assertTrue(messages.stream().anyMatch(m -> m.expectedReason().equals("TOPIC_MISMATCH")
                && !m.topic().equals(sensor.statusTopic())));
    }

    @Test
    void options() {
        SimulatorConfig c = SimulatorConfig.parse(new String[] {"scenario", "libre", "CAP-0001", "--interval", "5",
                "--only", "cap-0001, cap-0002"}, Map.of("MQTT_URL", "tcp://broker:1883"));
        assertEquals("tcp://broker:1883", c.broker());
        assertEquals(5, c.intervalSeconds());
        assertEquals(List.of("scenario", "libre", "CAP-0001"), c.command());
        assertEquals(1, c.filter(List.of(new SensorDefinition("CAP-0001", 1, 1), new SensorDefinition("CAP-0003", 1, 3))).size());

        assertEquals(List.of("run"), SimulatorConfig.parse(new String[0], Map.of()).command());
        assertThrows(IllegalArgumentException.class, () -> SimulatorConfig.parse(new String[] {"--change", "2"}, Map.of()));
        assertTrue(Scenario.of("DECONNECTE").isPresent());
    }
}
