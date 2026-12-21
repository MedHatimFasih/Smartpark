package ma.emsi.smartpark.parking.model;

import java.io.Serializable;
import java.util.Objects;

/** Clé composée de parking_staff : (user_id, parking_id). */
public class ParkingStaffId implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long userId;
    private Long parking;

    public ParkingStaffId() {
    }

    public ParkingStaffId(Long userId, Long parking) {
        this.userId = userId;
        this.parking = parking;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof ParkingStaffId that
                && Objects.equals(userId, that.userId) && Objects.equals(parking, that.parking);
    }

    @Override
    public int hashCode() {
        return Objects.hash(userId, parking);
    }
}
