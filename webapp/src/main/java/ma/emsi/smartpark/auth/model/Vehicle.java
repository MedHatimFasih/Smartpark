package ma.emsi.smartpark.auth.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import ma.emsi.smartpark.common.enums.SpotCategory;
import ma.emsi.smartpark.common.model.BaseEntity;

/** Véhicule d'un conducteur. */
@Entity
@Table(name = "vehicle")
public class Vehicle extends BaseEntity {

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private User user;

    @Column(name = "plate", nullable = false, unique = true)
    private String plate;

    @Enumerated(EnumType.STRING)
    @Column(name = "category", nullable = false)
    private SpotCategory category;

    @Column(name = "brand")
    private String brand;

    /** Réservé à JPA. */
    protected Vehicle() {
    }

    public Vehicle(User user, String plate, SpotCategory category, String brand) {
        this.user = user;
        this.plate = plate;
        this.category = category;
        this.brand = brand;
    }

    public User getUser() {
        return user;
    }

    public String getPlate() {
        return plate;
    }

    public SpotCategory getCategory() {
        return category;
    }

    public String getBrand() {
        return brand;
    }
}
