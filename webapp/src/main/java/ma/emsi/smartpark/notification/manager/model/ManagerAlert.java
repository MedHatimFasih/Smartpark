package ma.emsi.smartpark.notification.manager.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;
import ma.emsi.smartpark.common.enums.AlertSeverity;
import ma.emsi.smartpark.common.enums.NotificationType;

/**
 * Alerte d'un gestionnaire : une ligne de la table notification (partagée avec la partie conducteur de M9),
 * avec le parking, l'incident éventuel et la gravité. Parking et incident appartiennent à M2 et M3 :
 * on garde leurs identifiants.
 */
@Entity(name = "ManagerAlert")
@Table(name = "notification")
public class ManagerAlert {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private long userId;

    @Column(name = "parking_id", updatable = false)
    private Long parkingId;

    @Column(name = "incident_id", updatable = false)
    private Long incidentId;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40, updatable = false)
    private NotificationType type;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10, updatable = false)
    private AlertSeverity severity;

    @NotBlank
    @Size(max = 120)
    @Column(nullable = false, length = 120, updatable = false)
    private String title;

    @NotBlank
    @Size(max = 500)
    @Column(nullable = false, length = 500, updatable = false)
    private String message;

    @Column(name = "is_read", nullable = false)
    private boolean read;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected ManagerAlert() {
    }

    public ManagerAlert(long userId, Long parkingId, Long incidentId, NotificationType type, AlertSeverity severity,
                        String title, String message, LocalDateTime createdAt) {
        this.userId = userId;
        this.parkingId = parkingId;
        this.incidentId = incidentId;
        this.type = type;
        this.severity = severity;
        this.title = cut(title, 120);
        this.message = cut(message, 500);
        this.createdAt = createdAt;
    }

    private static String cut(String value, int max) {
        String v = value == null ? "" : value.trim();
        return v.length() <= max ? v : v.substring(0, max);
    }

    public void markRead() {
        this.read = true;
    }

    public Long getId() {
        return id;
    }

    public long getUserId() {
        return userId;
    }

    public Long getParkingId() {
        return parkingId;
    }

    public Long getIncidentId() {
        return incidentId;
    }

    public NotificationType getType() {
        return type;
    }

    public AlertSeverity getSeverity() {
        return severity;
    }

    public String getTitle() {
        return title;
    }

    public String getMessage() {
        return message;
    }

    public boolean isRead() {
        return read;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
