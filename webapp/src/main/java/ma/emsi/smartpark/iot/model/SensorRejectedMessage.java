package ma.emsi.smartpark.iot.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import ma.emsi.smartpark.common.model.BaseEntity;
import ma.emsi.smartpark.common.persistence.EntityManagers;

/** Message MQTT rejeté (capteur inconnu, JSON invalide, horodatage incohérent, topic incohérent). */
@Entity
@Table(name = "sensor_rejected_message")
public class SensorRejectedMessage extends BaseEntity {

    public static final int MAX_PAYLOAD = 1000;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "sensor_id", updatable = false)
    private Sensor sensor;

    @Column(name = "sensor_code", length = 40, updatable = false)
    private String sensorCode;

    @Column(name = "topic", nullable = false, updatable = false)
    private String topic;

    @Column(name = "payload", length = MAX_PAYLOAD, updatable = false)
    private String payload;

    @Enumerated(EnumType.STRING)
    @Column(name = "reason", nullable = false, updatable = false)
    private RejectReason reason;

    @Column(name = "received_at", nullable = false, updatable = false)
    private LocalDateTime receivedAt;

    protected SensorRejectedMessage() {
    }

    public SensorRejectedMessage(Sensor sensor, String sensorCode, String topic, String payload, RejectReason reason) {
        this.sensor = sensor;
        this.sensorCode = truncate(sensorCode, 40);
        this.topic = truncate(topic == null ? "" : topic, 255);
        this.payload = truncate(payload, MAX_PAYLOAD);
        this.reason = reason;
    }

    @PrePersist
    void onCreate() {
        receivedAt = EntityManagers.nowUtc();
    }

    private static String truncate(String text, int max) {
        return text == null || text.length() <= max ? text : text.substring(0, max);
    }

    public Sensor getSensor() {
        return sensor;
    }

    public String getSensorCode() {
        return sensorCode;
    }

    public String getTopic() {
        return topic;
    }

    public String getPayload() {
        return payload;
    }

    public RejectReason getReason() {
        return reason;
    }

    public LocalDateTime getReceivedAt() {
        return receivedAt;
    }
}
