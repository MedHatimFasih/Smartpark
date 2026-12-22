package ma.emsi.smartpark.parking.service;

import static ma.emsi.smartpark.TestUser.code;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Horaires d'ouverture : écriture en JSON, relecture et saisies refusées. */
class OpeningHoursTest {

    @Test
    void writtenHoursAreReadBack() {
        Map<String, List<String>> hours = Map.of("SUN", List.of("09:00", "13:00"), "MON", List.of("08:00", "20:00"), "TUE", List.of());
        String json = OpeningHours.toJson(hours);
        assertEquals("{\"MON\":[\"08:00\",\"20:00\"],\"SUN\":[\"09:00\",\"13:00\"]}", json);
        assertEquals(Map.of("MON", List.of("08:00", "20:00"), "SUN", List.of("09:00", "13:00")), OpeningHours.fromJson(json));
    }

    @Test
    void noHoursMeansAlwaysOpen() {
        assertNull(OpeningHours.toJson(null));
        assertNull(OpeningHours.toJson(Map.of("MON", List.of())));
        assertTrue(OpeningHours.fromJson(null).isEmpty());
        assertTrue(OpeningHours.fromJson(" ").isEmpty());
    }

    @Test
    void wrongHoursAreRefused() {
        assertEquals("VALIDATION_ERROR", code(() -> OpeningHours.toJson(Map.of("MON", List.of("08:00")))));
        assertEquals("VALIDATION_ERROR", code(() -> OpeningHours.toJson(Map.of("MON", List.of("20:00", "08:00")))));
        assertEquals("VALIDATION_ERROR", code(() -> OpeningHours.toJson(Map.of("MON", List.of("8h", "20:00")))));
        assertEquals("VALIDATION_ERROR", code(() -> OpeningHours.toJson(Map.of("LUNDI", List.of("08:00", "20:00")))));
    }
}
