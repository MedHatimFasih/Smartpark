package ma.emsi.smartpark.reservation.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import ma.emsi.smartpark.common.enums.ReservationStatus;
import ma.emsi.smartpark.common.model.BaseEntity;

/** Une ligne par changement de statut (ou prolongation). La table refuse modification et suppression. */
@Entity
@Table(name = "reservation_history")
public class ReservationHistory extends BaseEntity {

    @Column(name = "reservation_id", nullable = false)
    private long reservationId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private ReservationStatus status;

    /** null : action du système (expiration). */
    @Column(name = "author_id")
    private Long authorId;

    @Column(name = "reason")
    private String reason;

    @Column(name = "changed_at", nullable = false)
    private LocalDateTime changedAt;

    /** Réservé à JPA. */
    protected ReservationHistory() {
    }

    public ReservationHistory(long reservationId, ReservationStatus status, Long authorId, String reason) {
        this.reservationId = reservationId;
        this.status = status;
        this.authorId = authorId;
        this.reason = reason;
        this.changedAt = LocalDateTime.now(ZoneOffset.UTC);
    }

    public long getReservationId() {
        return reservationId;
    }

    public ReservationStatus getStatus() {
        return status;
    }

    public Long getAuthorId() {
        return authorId;
    }

    public String getReason() {
        return reason;
    }

    public LocalDateTime getChangedAt() {
        return changedAt;
    }
}
