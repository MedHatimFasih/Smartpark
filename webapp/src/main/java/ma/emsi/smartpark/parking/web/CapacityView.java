package ma.emsi.smartpark.parking.web;

import java.io.Serializable;
import ma.emsi.smartpark.contract.dto.OccupancySnapshot;

/** Compteurs de places pour les pages (classe à getters : l'EL des pages ne lit pas les records). */
public class CapacityView implements Serializable {

    private static final long serialVersionUID = 1L;

    private final int capacity;
    private final int freeSpots;
    private final int reservedSpots;
    private final int occupiedSpots;
    private final int unavailableSpots;
    private final int occupancyPercent;

    public CapacityView(OccupancySnapshot s) {
        this.capacity = s.capacity();
        this.freeSpots = s.free();
        this.reservedSpots = s.reserved();
        this.occupiedSpots = s.occupied();
        this.unavailableSpots = s.unavailable();
        this.occupancyPercent = s.rate().movePointRight(2).intValue();
    }

    public int getCapacity() {
        return capacity;
    }

    public int getFreeSpots() {
        return freeSpots;
    }

    public int getReservedSpots() {
        return reservedSpots;
    }

    public int getOccupiedSpots() {
        return occupiedSpots;
    }

    public int getUnavailableSpots() {
        return unavailableSpots;
    }

    public int getOccupancyPercent() {
        return occupancyPercent;
    }
}
