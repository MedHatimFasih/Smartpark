package ma.emsi.smartpark.parking.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import ma.emsi.smartpark.common.persistence.EntityManagers;

/**
 * Affectation d'un gestionnaire ou d'un agent à un parking. Table parking_staff.
 * L'utilisateur est gardé par son identifiant : la classe User appartient à M1.
 */
@Entity
@Table(name = "parking_staff")
@IdClass(ParkingStaffId.class)
public class ParkingStaff {

    @Id
    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Id
    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "parking_id", nullable = false)
    private Parking parking;

    @Enumerated(EnumType.STRING)
    @Column(name = "staff_role", nullable = false)
    private StaffRole staffRole;

    @Column(name = "assigned_at", nullable = false, updatable = false)
    private LocalDateTime assignedAt;

    @Column(name = "assigned_by", updatable = false)
    private Long assignedBy;

    protected ParkingStaff() {
    }

    public ParkingStaff(Long userId, Parking parking, StaffRole staffRole, Long assignedBy) {
        this.userId = userId;
        this.parking = parking;
        this.staffRole = staffRole;
        this.assignedBy = assignedBy;
    }

    @PrePersist
    void onCreate() {
        assignedAt = EntityManagers.nowUtc();
    }

    public Long getUserId() {
        return userId;
    }

    public Parking getParking() {
        return parking;
    }

    public StaffRole getStaffRole() {
        return staffRole;
    }

    public LocalDateTime getAssignedAt() {
        return assignedAt;
    }

    public Long getAssignedBy() {
        return assignedBy;
    }
}
