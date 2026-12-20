package ma.emsi.smartpark.contract.dto;

/** Parking vu par les autres modules. */
public record ParkingSummary(
        long id,
        String name,
        String address,
        double latitude,
        double longitude,
        int freeSpots) {
}
