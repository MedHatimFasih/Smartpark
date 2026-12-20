package ma.emsi.smartpark.spot.model;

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
import ma.emsi.smartpark.common.enums.SpotStatus;
import ma.emsi.smartpark.common.enums.StatusSource;
import ma.emsi.smartpark.common.model.BaseEntity;
import ma.emsi.smartpark.common.persistence.EntityManagers;

/** Ligne d'historique d'une place, en écriture seule (déclencheurs MySQL). Table spot_status_history. */
@Entity
@Table(name = "spot_status_history")
public class SpotStatusHistory extends BaseEntity {

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "spot_id", nullable = false, updatable = false)
    private Spot spot;

    @Enumerated(EnumType.STRING)
    @Column(name = "old_status", nullable = false, updatable = false)
    private SpotStatus oldStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "new_status", nullable = false, updatable = false)
    private SpotStatus newStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "source", nullable = false, updatable = false)
    private StatusSource source;

    @Column(name = "reason", length = 255, updatable = false)
    private String reason;

    /** Utilisateur (classe de M1) gardé par son identifiant ; null = système ou capteur. */
    @Column(name = "changed_by", updatable = false)
    private Long changedBy;

    @Column(name = "changed_at", nullable = false, updatable = false)
    private LocalDateTime changedAt;

    protected SpotStatusHistory() {
    }

    public SpotStatusHistory(Spot spot, SpotStatus oldStatus, SpotStatus newStatus, StatusSource source,
                             String reason, Long changedBy) {
        this.spot = spot;
        this.oldStatus = oldStatus;
        this.newStatus = newStatus;
        this.source = source;
        this.reason = reason;
        this.changedBy = changedBy;
    }

    @PrePersist
    void onCreate() {
        changedAt = EntityManagers.nowUtc();
    }

    public Spot getSpot() {
        return spot;
    }

    public SpotStatus getOldStatus() {
        return oldStatus;
    }

    public SpotStatus getNewStatus() {
        return newStatus;
    }

    public StatusSource getSource() {
        return source;
    }

    public String getReason() {
        return reason;
    }

    public Long getChangedBy() {
        return changedBy;
    }

    public LocalDateTime getChangedAt() {
        return changedAt;
    }
}
