package ma.emsi.smartpark.pricing.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.time.LocalDateTime;
import ma.emsi.smartpark.common.model.BaseEntity;
import ma.emsi.smartpark.common.persistence.EntityManagers;

/** Jour férié saisi par l'administrateur (coefficient dimanche et jours fériés). Table holiday. */
@Entity
@Table(name = "holiday")
public class Holiday extends BaseEntity {

    @NotNull
    @Column(name = "day", nullable = false, unique = true)
    private LocalDate day;

    @NotBlank
    @Size(max = 80)
    @Column(name = "label", nullable = false, length = 80)
    private String label;

    @Column(name = "created_by", updatable = false)
    private Long createdBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected Holiday() {
    }

    public Holiday(LocalDate day, String label, Long createdBy) {
        this.day = day;
        this.label = label;
        this.createdBy = createdBy;
    }

    @PrePersist
    void onCreate() {
        createdAt = EntityManagers.nowUtc();
    }

    public LocalDate getDay() {
        return day;
    }

    public String getLabel() {
        return label;
    }

    public Long getCreatedBy() {
        return createdBy;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
