package ma.emsi.smartpark.iot.service;

import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Règles de validation des messages MQTT, sans dépendance au serveur (testées par JUnit). */
public final class MqttMessageParser {

    private static final Pattern TOPIC = Pattern.compile("^smartpark/(\\d{1,18})/spots/(\\d{1,18})/status$");

    /** Parking et place lus dans le topic. */
    public record TopicRef(long parkingId, long spotId) {
    }

    private MqttMessageParser() {
    }

    public static Optional<TopicRef> parseTopic(String topic) {
        if (topic == null) {
            return Optional.empty();
        }
        Matcher m = TOPIC.matcher(topic);
        return m.matches() ? Optional.of(new TopicRef(Long.parseLong(m.group(1)), Long.parseLong(m.group(2))))
                : Optional.empty();
    }

    /** ts en ISO-8601 (2026-12-20T17:30:00Z) ou en millisecondes depuis 1970. */
    public static Optional<Instant> parseTimestamp(String text) {
        if (text == null || text.isBlank()) {
            return Optional.empty();
        }
        try {
            if (text.chars().allMatch(Character::isDigit)) {
                return Optional.of(Instant.ofEpochMilli(Long.parseLong(text)));
            }
            return Optional.of(Instant.parse(text));
        } catch (DateTimeParseException | NumberFormatException e) {
            return Optional.empty();
        }
    }

    /** Horodatage cohérent : ni dans le futur (au-delà du décalage toléré), ni trop ancien. */
    public static boolean isTimestampAcceptable(Instant ts, Instant now, Duration skew, Duration maxAge) {
        return !ts.isAfter(now.plus(skew)) && !ts.isBefore(now.minus(maxAge));
    }

    /** Nombre de changements libre/occupé dans une suite chronologique de valeurs. */
    public static int countFlips(List<Boolean> values) {
        int flips = 0;
        for (int i = 1; i < values.size(); i++) {
            if (!values.get(i).equals(values.get(i - 1))) {
                flips++;
            }
        }
        return flips;
    }
}
