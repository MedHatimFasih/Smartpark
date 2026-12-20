package ma.emsi.smartpark.iot.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Lecture des messages capteurs (topic smartpark/{parkingId}/spots/{spotId}/status). */
class MqttMessageParserTest {

    @Test
    void topic() {
        MqttMessageParser.TopicRef ref = MqttMessageParser.parseTopic("smartpark/3/spots/42/status").orElseThrow();
        assertEquals(3, ref.parkingId());
        assertEquals(42, ref.spotId());
        assertTrue(MqttMessageParser.parseTopic("smartpark/3/spots/abc/status").isEmpty());
        assertTrue(MqttMessageParser.parseTopic("other/3/spots/4/status").isEmpty());
        assertTrue(MqttMessageParser.parseTopic(null).isEmpty());
    }

    @Test
    void timestamps() {
        assertEquals(Instant.parse("2026-12-20T17:30:00Z"), MqttMessageParser.parseTimestamp("2026-12-20T17:30:00Z").orElseThrow());
        assertEquals(Instant.ofEpochMilli(1000), MqttMessageParser.parseTimestamp("1000").orElseThrow());
        assertTrue(MqttMessageParser.parseTimestamp("hier").isEmpty());

        Instant now = Instant.parse("2026-12-20T12:00:00Z");
        Duration skew = Duration.ofSeconds(30);
        Duration maxAge = Duration.ofHours(1);
        assertTrue(MqttMessageParser.isTimestampAcceptable(now.minusSeconds(10), now, skew, maxAge));
        assertFalse(MqttMessageParser.isTimestampAcceptable(now.plusSeconds(60), now, skew, maxAge));
        assertFalse(MqttMessageParser.isTimestampAcceptable(now.minus(Duration.ofHours(2)), now, skew, maxAge));
    }

    @Test
    void flips() {
        assertEquals(0, MqttMessageParser.countFlips(List.of(true, true, true)));
        assertEquals(3, MqttMessageParser.countFlips(List.of(true, false, true, false)));
        assertEquals(0, MqttMessageParser.countFlips(List.of()));
    }
}
