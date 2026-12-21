package ma.emsi.smartpark.dashboard.repository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import ma.emsi.smartpark.dashboard.model.DashboardStats;
import ma.emsi.smartpark.dashboard.model.DashboardStats.HourAmount;
import ma.emsi.smartpark.dashboard.model.DashboardStats.HourCount;
import ma.emsi.smartpark.dashboard.model.DashboardStats.StatusCount;
import ma.emsi.smartpark.dashboard.model.DashboardStats.Stay;

/**
 * Agrégations SQL, tous parkings en une fois. Les dates sont groupées par heure UTC ; le service les range par jour
 * du Maroc (décalage d'heures entières, qui a changé selon les périodes).
 */
@ApplicationScoped
public class DashboardRepository {

    private static final DateTimeFormatter HOUR = DateTimeFormatter.ofPattern("yyyy-MM-dd HH");
    private static final String SPOT_PARKING = " JOIN parking_spot s ON s.id = r.spot_id JOIN parking_zone z ON z.id = s.zone_id ";

    @PersistenceContext(unitName = "smartparkPU")
    private EntityManager em;

    /** revenueFrom : début des revenus. recent : début des autres statistiques. */
    public DashboardStats load(LocalDateTime revenueFrom, LocalDateTime recent) {
        return new DashboardStats(revenue(revenueFrom), reservations(recent), stays(recent), entries(recent), incidents(recent));
    }

    /** Un débit remboursé reste compté, et le remboursement est soustrait à sa propre date. */
    private List<HourAmount> revenue(LocalDateTime from) {
        return rows("SELECT z.parking_id, DATE_FORMAT(COALESCE(p.processed_at, p.created_at), '%Y-%m-%d %H') AS h,"
                + " SUM(IF(p.type = 'REFUND', -p.amount, p.amount))"
                + " FROM payment p LEFT JOIN reservation r ON r.id = p.reservation_id"
                + " LEFT JOIN parking_spot s ON s.id = r.spot_id LEFT JOIN parking_zone z ON z.id = s.zone_id"
                + " WHERE p.status IN ('SUCCEEDED', 'REFUNDED') AND COALESCE(p.processed_at, p.created_at) >= ?1"
                + " GROUP BY z.parking_id, h", from).stream()
                .map(c -> new HourAmount(c[0] == null ? null : number(c[0]), hour(c[1]), (BigDecimal) c[2])).toList();
    }

    private List<StatusCount> reservations(LocalDateTime from) {
        return rows("SELECT z.parking_id, r.status, COUNT(*) FROM reservation r" + SPOT_PARKING
                + "WHERE r.start_time >= ?1 GROUP BY z.parking_id, r.status", from).stream()
                .map(DashboardRepository::status).toList();
    }

    private List<Stay> stays(LocalDateTime from) {
        return rows("SELECT z.parking_id, COUNT(*), SUM(TIMESTAMPDIFF(SECOND, ps.entry_time, ps.exit_time))"
                + " FROM parking_session ps JOIN reservation r ON r.id = ps.reservation_id" + SPOT_PARKING
                + "WHERE ps.exit_time >= ?1 GROUP BY z.parking_id", from).stream()
                .map(c -> new Stay(number(c[0]), number(c[1]), number(c[2]))).toList();
    }

    private List<HourCount> entries(LocalDateTime from) {
        return rows("SELECT z.parking_id, DATE_FORMAT(ps.entry_time, '%Y-%m-%d %H') AS h, COUNT(*)"
                + " FROM parking_session ps JOIN reservation r ON r.id = ps.reservation_id" + SPOT_PARKING
                + "WHERE ps.entry_time >= ?1 GROUP BY z.parking_id, h", from).stream()
                .map(c -> new HourCount(number(c[0]), hour(c[1]), number(c[2]))).toList();
    }

    private List<StatusCount> incidents(LocalDateTime from) {
        return rows("SELECT parking_id, status, COUNT(*) FROM incident WHERE status <> 'CLOSED' OR closed_at >= ?1"
                + " GROUP BY parking_id, status", from).stream()
                .map(DashboardRepository::status).toList();
    }

    private List<Object[]> rows(String sql, LocalDateTime from) {
        List<?> list = em.createNativeQuery(sql).setParameter(1, from).getResultList();
        return list.stream().map(row -> (Object[]) row).toList();
    }

    private static StatusCount status(Object[] c) {
        return new StatusCount(number(c[0]), String.valueOf(c[1]), number(c[2]));
    }

    private static long number(Object value) {
        return ((Number) value).longValue();
    }

    private static LocalDateTime hour(Object value) {
        return LocalDateTime.parse(String.valueOf(value), HOUR);
    }
}
