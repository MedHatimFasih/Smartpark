package ma.emsi.smartpark.iot.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ma.emsi.smartpark.common.enums.SpotStatus;
import ma.emsi.smartpark.iot.service.OccupancyPolicy.Verdict;
import org.junit.jupiter.api.Test;

/** Mesure du capteur confrontée à l'état de la place, et topics MQTT. */
class OccupancyPolicyTest {

    @Test
    void placeLibreVue() {
        for (SpotStatus status : SpotStatus.values()) {
            assertEquals(Verdict.CONSISTENT, OccupancyPolicy.evaluate(status, false), status.name());
        }
    }

    @Test
    void vehiculeDetecte() {
        assertEquals(Verdict.CONSISTENT, OccupancyPolicy.evaluate(SpotStatus.RESERVEE, true));
        assertEquals(Verdict.CONSISTENT, OccupancyPolicy.evaluate(SpotStatus.OCCUPEE, true));
        assertEquals(Verdict.VEHICLE_ON_FREE_SPOT, OccupancyPolicy.evaluate(SpotStatus.LIBRE, true));
        assertEquals(Verdict.VEHICLE_ON_UNAVAILABLE_SPOT, OccupancyPolicy.evaluate(SpotStatus.INDISPONIBLE, true));
        assertTrue(OccupancyPolicy.describe(Verdict.VEHICLE_ON_FREE_SPOT, "A01", "CAP-0001").contains("A01"));
    }

    @Test
    void topics() {
        assertEquals("smartpark/3/spots/42/status", MqttTopics.status(3, 42));
        assertTrue(MqttTopics.isStatus(MqttTopics.status(3, 42)));
        assertEquals("CAP-0001", MqttTopics.availabilitySensor("smartpark/sensors/cap-0001/availability").orElseThrow());
        assertTrue(MqttTopics.availabilitySensor("smartpark/sensors/a/availability").isEmpty());
        assertTrue(MqttTopics.availabilitySensor("smartpark/3/spots/42/status").isEmpty());
        assertTrue(MqttTopics.availabilitySensor(null).isEmpty());
    }
}
