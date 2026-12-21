package ma.emsi.smartpark.dashboard.model;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import ma.emsi.smartpark.common.enums.ReservationStatus;

/**
 * Vue d'ensemble. Occupation lue en direct, le reste a 60 s au plus. Montants en DH.
 * averageStayMinutes : null sans stationnement terminé. subscriptionsMonth : administrateur sans filtre, sinon null.
 */
public record Overview(Occupancy occupancy, BigDecimal revenueToday, BigDecimal revenueMonth, BigDecimal subscriptionsMonth,
                       Map<ReservationStatus, Long> reservations, Long averageStayMinutes, Incidents incidents,
                       List<ParkingRow> parkings) {

    /** ratePercent = (occupées + réservées) / places actives. */
    public record Occupancy(int capacity, int free, int reserved, int occupied, int unavailable, BigDecimal ratePercent) {
    }

    /** closed : clôturés pendant les 30 derniers jours. */
    public record Incidents(long open, long inProgress, long closed) {
    }

    /** Une ligne de la comparaison des parkings. openIncidents : ouverts ou en cours. */
    public record ParkingRow(long id, String name, Occupancy occupancy, BigDecimal revenueMonth, long reservations,
                             Long averageStayMinutes, long openIncidents) {
    }
}
