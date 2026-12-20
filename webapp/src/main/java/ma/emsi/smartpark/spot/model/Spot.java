package ma.emsi.smartpark.spot.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;
import ma.emsi.smartpark.common.enums.SpotCategory;
import ma.emsi.smartpark.common.enums.SpotStatus;
import ma.emsi.smartpark.common.model.BaseEntity;
import ma.emsi.smartpark.common.persistence.EntityManagers;

/**
 * Place de stationnement. Table parking_spot.
 * La zone appartient à M2 : elle est gardée par son identifiant (zone_id), pas par une relation JPA vers une classe de M2.
 * L'état ne change que par SpotStateService (machine d'états + historique).
 */
@Entity
@Table(name = "parking_spot", uniqueConstraints = @UniqueConstraint(columnNames = {"zone_id", "number"}))
public class Spot extends BaseEntity {

    @NotNull
    @Column(name = "zone_id", nullable = false, updatable = false)
    private Long zoneId;

    @NotBlank
    @Size(max = 10)
    @Column(name = "number", nullable = false, length = 10)
    private String number;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "category", nullable = false)
    private SpotCategory category = SpotCategory.STANDARD;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private SpotStatus status = SpotStatus.LIBRE;

    @Min(0)
    @Column(name = "walking_meters", nullable = false)
    private int walkingMeters;

    @Column(name = "active", nullable = false)
    private boolean active = true;

    @Column(name = "deleted_at")
    private LocalDateTime deletedAt;

    /** Verrouillage optimiste : deux modifications simultanées ne s'écrasent pas. */
    @Version
    @Column(name = "version", nullable = false)
    private int version;

    protected Spot() {
    }

    public Spot(Long zoneId, String number, SpotCategory category, int walkingMeters) {
        this.zoneId = zoneId;
        this.number = number;
        this.category = category;
        this.walkingMeters = walkingMeters;
    }

    public void update(String number, SpotCategory category, int walkingMeters) {
        this.number = number;
        this.category = category;
        this.walkingMeters = walkingMeters;
    }

    /** Réservé à SpotStateServiceImpl, après contrôle de la transition. */
    public void applyStatus(SpotStatus status) {
        this.status = status;
    }

    public void markDeleted() {
        this.active = false;
        this.deletedAt = EntityManagers.nowUtc();
    }

    public Long getZoneId() {
        return zoneId;
    }

    public String getNumber() {
        return number;
    }

    public SpotCategory getCategory() {
        return category;
    }

    public SpotStatus getStatus() {
        return status;
    }

    public int getWalkingMeters() {
        return walkingMeters;
    }

    public boolean isActive() {
        return active;
    }

    public LocalDateTime getDeletedAt() {
        return deletedAt;
    }

    public int getVersion() {
        return version;
    }
}
