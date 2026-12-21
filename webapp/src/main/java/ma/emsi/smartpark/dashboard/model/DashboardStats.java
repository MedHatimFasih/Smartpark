package ma.emsi.smartpark.dashboard.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/** Statistiques de tous les parkings, déjà agrégées par SQL. Heures en UTC. */
public record DashboardStats(
        List<HourAmount> revenue,
        List<StatusCount> reservations,
        List<Stay> stays,
        List<HourCount> entries,
        List<StatusCount> incidents) {

    /** Revenu net d'une heure. parkingId : null pour les abonnements, liés à aucun parking. */
    public record HourAmount(Long parkingId, LocalDateTime hour, BigDecimal amount) {
    }

    /** Nombre de lignes dans un statut (réservations ou incidents). */
    public record StatusCount(long parkingId, String status, long count) {
    }

    /** Stationnements terminés : nombre et durée totale. */
    public record Stay(long parkingId, long count, long seconds) {
    }

    /** Nombre d'entrées dans une heure. */
    public record HourCount(long parkingId, LocalDateTime hour, long count) {
    }
}
