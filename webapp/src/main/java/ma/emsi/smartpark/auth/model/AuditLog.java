package ma.emsi.smartpark.auth.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import ma.emsi.smartpark.common.model.BaseEntity;

/** Ligne du journal d'audit. MySQL interdit de la modifier ou de la supprimer. */
@Entity
@Table(name = "audit_log")
public class AuditLog extends BaseEntity {

    /** Null si le compte est inconnu. */
    @ManyToOne
    @JoinColumn(name = "user_id")
    private User user;

    @Column(name = "action", nullable = false)
    private String action;

    @Column(name = "result", nullable = false)
    private String result;

    @Column(name = "ip_address")
    private String ipAddress;

    @Column(name = "device")
    private String device;

    @Column(name = "details")
    private String details;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    /** Réservé à JPA. */
    protected AuditLog() {
    }

    public AuditLog(User user, String action, String result, String ipAddress, String device, String details) {
        this.user = user;
        this.action = action;
        this.result = result;
        this.ipAddress = ipAddress;
        this.device = device != null && device.length() > 255 ? device.substring(0, 255) : device;
        this.details = details;
        this.createdAt = LocalDateTime.now(ZoneOffset.UTC);
    }

    public User getUser() {
        return user;
    }

    public String getAction() {
        return action;
    }

    public String getResult() {
        return result;
    }

    public String getIpAddress() {
        return ipAddress;
    }

    public String getDevice() {
        return device;
    }

    public String getDetails() {
        return details;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
