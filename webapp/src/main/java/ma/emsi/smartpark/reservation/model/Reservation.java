package ma.emsi.smartpark.reservation.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import ma.emsi.smartpark.common.enums.ReservationStatus;
import ma.emsi.smartpark.common.model.BaseEntity;

/** Réservation d'une place sur un créneau [début ; fin[, en UTC. Les autres modules sont désignés par leur identifiant. */
@Entity
@Table(name = "reservation")
public class Reservation extends BaseEntity {

    @Column(name = "user_id", nullable = false)
    private long userId;

    @Column(name = "vehicle_id", nullable = false)
    private long vehicleId;

    @Column(name = "spot_id", nullable = false)
    private long spotId;

    @Column(name = "pricing_rule_id", nullable = false)
    private long pricingRuleId;

    @Column(name = "start_time", nullable = false)
    private LocalDateTime startTime;

    @Column(name = "end_time", nullable = false)
    private LocalDateTime endTime;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private ReservationStatus status;

    @Column(name = "guaranteed_price", nullable = false)
    private BigDecimal guaranteedPrice;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    /** Filet de sécurité : deux modifications simultanées de la même réservation, la seconde échoue. */
    @Version
    @Column(name = "version", nullable = false)
    private int version;

    /** Réservé à JPA. */
    protected Reservation() {
    }

    public Reservation(long userId, long vehicleId, long spotId, long pricingRuleId,
                       LocalDateTime startTime, LocalDateTime endTime, BigDecimal guaranteedPrice) {
        this.userId = userId;
        this.vehicleId = vehicleId;
        this.spotId = spotId;
        this.pricingRuleId = pricingRuleId;
        this.startTime = startTime;
        this.endTime = endTime;
        this.guaranteedPrice = guaranteedPrice;
        this.status = ReservationStatus.CONFIRMEE;
        this.createdAt = LocalDateTime.now(ZoneOffset.UTC);
    }

    public long getUserId() {
        return userId;
    }

    public long getVehicleId() {
        return vehicleId;
    }

    public long getSpotId() {
        return spotId;
    }

    public long getPricingRuleId() {
        return pricingRuleId;
    }

    public LocalDateTime getStartTime() {
        return startTime;
    }

    public LocalDateTime getEndTime() {
        return endTime;
    }

    public ReservationStatus getStatus() {
        return status;
    }

    public BigDecimal getGuaranteedPrice() {
        return guaranteedPrice;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void changeStatus(ReservationStatus status) {
        this.status = status;
    }

    public void extendTo(LocalDateTime endTime, long pricingRuleId, BigDecimal guaranteedPrice) {
        this.endTime = endTime;
        this.pricingRuleId = pricingRuleId;
        this.guaranteedPrice = guaranteedPrice;
    }
}
