package ma.emsi.smartpark.access.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import ma.emsi.smartpark.common.model.BaseEntity;

/** Présence d'un véhicule : une ligne par réservation, créée à l'entrée et fermée à la sortie. Dates en UTC. */
@Entity
@Table(name = "parking_session")
public class ParkingSession extends BaseEntity {

    private static final long serialVersionUID = 1L;

    @Column(name = "reservation_id", nullable = false)
    private long reservationId;

    @Column(name = "entry_time", nullable = false)
    private LocalDateTime entryTime;

    @Column(name = "exit_time")
    private LocalDateTime exitTime;

    @Column(name = "entry_agent_id", nullable = false)
    private long entryAgentId;

    @Column(name = "exit_agent_id")
    private Long exitAgentId;

    @Column(name = "penalty", nullable = false)
    private BigDecimal penalty = BigDecimal.ZERO;

    @Column(name = "final_amount")
    private BigDecimal finalAmount;

    /** Réservé à JPA. */
    protected ParkingSession() {
    }

    public ParkingSession(long reservationId, LocalDateTime entryTime, long entryAgentId) {
        this.reservationId = reservationId;
        this.entryTime = entryTime;
        this.entryAgentId = entryAgentId;
    }

    public void close(LocalDateTime exitTime, long exitAgentId, BigDecimal penalty, BigDecimal finalAmount) {
        this.exitTime = exitTime;
        this.exitAgentId = exitAgentId;
        this.penalty = penalty;
        this.finalAmount = finalAmount;
    }

    public LocalDateTime getEntryTime() {
        return entryTime;
    }

    public LocalDateTime getExitTime() {
        return exitTime;
    }

    public BigDecimal getFinalAmount() {
        return finalAmount;
    }
}
