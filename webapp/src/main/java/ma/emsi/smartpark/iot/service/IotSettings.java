package ma.emsi.smartpark.iot.service;

import jakarta.enterprise.context.ApplicationScoped;
import java.time.Duration;

/**
 * Réglages de M4, lus dans les propriétés système puis les variables d'environnement (jamais dans le code) :
 * MQTT_URL / smartpark.mqtt.url (tcp://localhost:1883), MQTT_ENABLED / smartpark.mqtt.enabled (true),
 * MQTT_USERNAME et MQTT_PASSWORD (vides : connexion anonyme), MQTT_CLIENT_ID (smartpark-server-xxxxxxxx),
 * IOT_OFFLINE_SECONDS (90), IOT_RETENTION_DAYS (90).
 */
@ApplicationScoped
public class IotSettings {

    /** Topic des mesures : smartpark/{parkingId}/spots/{spotId}/status (voir MqttTopics). */
    public static final String TOPIC_FILTER = MqttTopics.STATUS_FILTER;
    /** QoS 1 : au moins une fois. Un message peut donc arriver deux fois : voir le contrôle des doublons. */
    public static final int QOS = 1;
    /** Horodatage accepté jusqu'à 30 s dans le futur (horloges légèrement décalées). */
    public static final Duration MAX_CLOCK_SKEW = Duration.ofSeconds(30);
    /** Horodatage refusé au-delà de 10 min dans le passé. */
    public static final Duration MAX_AGE = Duration.ofMinutes(10);
    /** Rebond : plus de 5 changements d'état en 1 min. */
    public static final int MAX_FLIPS_PER_MINUTE = 5;
    /** Taille maximale d'un message capteur (octets). Au-delà : rejeté sans être lu. */
    public static final int MAX_PAYLOAD_BYTES = 1024;

    public String mqttUrl() {
        return value("smartpark.mqtt.url", "MQTT_URL", "tcp://localhost:1883");
    }

    public boolean mqttEnabled() {
        return Boolean.parseBoolean(value("smartpark.mqtt.enabled", "MQTT_ENABLED", "true"));
    }

    /** Vide = connexion anonyme (broker de développement). */
    public String mqttUsername() {
        return value("smartpark.mqtt.username", "MQTT_USERNAME", "");
    }

    public String mqttPassword() {
        return value("smartpark.mqtt.password", "MQTT_PASSWORD", "");
    }

    /** Vide = identifiant aléatoire (plusieurs serveurs peuvent tourner en même temps). */
    public String mqttClientId() {
        return value("smartpark.mqtt.clientId", "MQTT_CLIENT_ID", "");
    }

    public int offlineSeconds() {
        return Math.max(30, intValue("smartpark.iot.offlineSeconds", "IOT_OFFLINE_SECONDS", 90));
    }

    public int retentionDays() {
        return Math.max(1, intValue("smartpark.iot.retentionDays", "IOT_RETENTION_DAYS", 90));
    }

    private static int intValue(String property, String env, int fallback) {
        try {
            return Integer.parseInt(value(property, env, String.valueOf(fallback)));
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static String value(String property, String env, String fallback) {
        String v = System.getProperty(property);
        if (v == null || v.isBlank()) {
            v = System.getenv(env);
        }
        return v == null || v.isBlank() ? fallback : v.trim();
    }
}
