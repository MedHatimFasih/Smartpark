package ma.emsi.smartpark.parking.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import ma.emsi.smartpark.common.model.BaseEntity;
import ma.emsi.smartpark.common.persistence.EntityManagers;

/** Parking : adresse, position GPS (WGS84), horaires, état. Table parking. */
@Entity
@Table(name = "parking")
public class Parking extends BaseEntity {

    @NotBlank
    @Size(max = 120)
    @Column(name = "name", nullable = false, length = 120)
    private String name;

    @NotBlank
    @Size(max = 255)
    @Column(name = "address", nullable = false)
    private String address;

    @NotNull
    @DecimalMin("-90")
    @DecimalMax("90")
    @Column(name = "latitude", nullable = false, precision = 9, scale = 6)
    private BigDecimal latitude;

    @NotNull
    @DecimalMin("-180")
    @DecimalMax("180")
    @Column(name = "longitude", nullable = false, precision = 9, scale = 6)
    private BigDecimal longitude;

    /** JSON : {"MON":["07:00","23:00"], ...}. Validé par OpeningHours. */
    @Column(name = "opening_hours", columnDefinition = "JSON")
    private String openingHours;

    @Column(name = "active", nullable = false)
    private boolean active = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @Column(name = "created_by", updatable = false)
    private Long createdBy;

    @Column(name = "deleted_at")
    private LocalDateTime deletedAt;

    @Version
    @Column(name = "version", nullable = false)
    private int version;

    @OneToMany(mappedBy = "parking")
    @OrderBy("floor ASC, code ASC")
    private List<ParkingZone> zones = new ArrayList<>();

    protected Parking() {
    }

    public Parking(String name, String address, BigDecimal latitude, BigDecimal longitude, String openingHours, Long createdBy) {
        this.name = name;
        this.address = address;
        this.latitude = latitude;
        this.longitude = longitude;
        this.openingHours = openingHours;
        this.createdBy = createdBy;
    }

    @PrePersist
    void onCreate() {
        createdAt = EntityManagers.nowUtc();
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = EntityManagers.nowUtc();
    }

    public void update(String name, String address, BigDecimal latitude, BigDecimal longitude, String openingHours) {
        this.name = name;
        this.address = address;
        this.latitude = latitude;
        this.longitude = longitude;
        this.openingHours = openingHours;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    /** Suppression logique : le parking garde son historique (réservations, paiements). */
    public void markDeleted() {
        this.active = false;
        this.deletedAt = EntityManagers.nowUtc();
    }

    public boolean isDeleted() {
        return deletedAt != null;
    }

    public String getName() {
        return name;
    }

    public String getAddress() {
        return address;
    }

    public BigDecimal getLatitude() {
        return latitude;
    }

    public BigDecimal getLongitude() {
        return longitude;
    }

    public String getOpeningHours() {
        return openingHours;
    }

    public boolean isActive() {
        return active;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public Long getCreatedBy() {
        return createdBy;
    }

    public LocalDateTime getDeletedAt() {
        return deletedAt;
    }

    public int getVersion() {
        return version;
    }

    public List<ParkingZone> getZones() {
        return zones;
    }
}
