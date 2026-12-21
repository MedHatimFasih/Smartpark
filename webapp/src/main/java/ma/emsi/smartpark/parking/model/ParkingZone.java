package ma.emsi.smartpark.parking.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;
import ma.emsi.smartpark.common.model.BaseEntity;
import ma.emsi.smartpark.common.persistence.EntityManagers;

/** Zone d'un parking, ex. « Niveau -1 - Zone B ». Code unique dans le parking. Table parking_zone. */
@Entity
@Table(name = "parking_zone", uniqueConstraints = @UniqueConstraint(columnNames = {"parking_id", "code"}))
public class ParkingZone extends BaseEntity {

    @NotNull
    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "parking_id", nullable = false, updatable = false)
    private Parking parking;

    @NotBlank
    @Size(max = 20)
    @Column(name = "code", nullable = false, length = 20)
    private String code;

    @NotBlank
    @Size(max = 80)
    @Column(name = "label", nullable = false, length = 80)
    private String label;

    @Min(-10)
    @Max(50)
    @Column(name = "floor", nullable = false)
    private int floor;

    @Column(name = "active", nullable = false)
    private boolean active = true;

    @Column(name = "deleted_at")
    private LocalDateTime deletedAt;

    @Version
    @Column(name = "version", nullable = false)
    private int version;

    protected ParkingZone() {
    }

    public ParkingZone(Parking parking, String code, String label, int floor) {
        this.parking = parking;
        this.code = code;
        this.label = label;
        this.floor = floor;
    }

    public void update(String code, String label, int floor) {
        this.code = code;
        this.label = label;
        this.floor = floor;
    }

    public void markDeleted() {
        this.active = false;
        this.deletedAt = EntityManagers.nowUtc();
    }

    public Parking getParking() {
        return parking;
    }

    public String getCode() {
        return code;
    }

    public String getLabel() {
        return label;
    }

    public int getFloor() {
        return floor;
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
