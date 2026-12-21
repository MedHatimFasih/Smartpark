package ma.emsi.smartpark.reservation.repository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import ma.emsi.smartpark.common.enums.SpotCategory;
import ma.emsi.smartpark.parking.service.OpeningHours;

/**
 * Lectures directes des tables d'autres modules (véhicules M1, places et parkings M2/M3, profils de score).
 * shortcut: SQL natif en attendant M2 et M3 ; passer par ParkingQueryService quand Idriss l'aura livré.
 */
@ApplicationScoped
public class ReservationLookups {

    /** Véhicule du conducteur. */
    public record VehicleOption(long id, String plate, SpotCategory category) implements java.io.Serializable {
    }

    /** Place et parking, pour l'affichage. */
    public record SpotLabel(long spotId, String number, long parkingId, String parkingName, SpotCategory category)
            implements java.io.Serializable {
    }

    /** Poids du score, dont la somme vaut 1. */
    public record Weights(String profile, double distance, double price, double category, double walking) {
    }

    @PersistenceContext(unitName = "smartparkPU")
    private EntityManager em;

    public List<VehicleOption> vehicles(long userId) {
        List<?> rows = em.createNativeQuery("SELECT id, plate, category FROM vehicle WHERE user_id = ?1 ORDER BY plate")
                .setParameter(1, userId).getResultList();
        return rows.stream().map(r -> {
            Object[] c = (Object[]) r;
            return new VehicleOption(((Number) c[0]).longValue(), (String) c[1], SpotCategory.valueOf((String) c[2]));
        }).toList();
    }

    /** Catégorie du véhicule s'il appartient au conducteur ; verrouille le véhicule : deux réservations du même véhicule passent l'une après l'autre. */
    public Optional<SpotCategory> lockVehicle(long vehicleId, long userId) {
        List<?> rows = em.createNativeQuery("SELECT category FROM vehicle WHERE id = ?1 AND user_id = ?2 FOR UPDATE")
                .setParameter(1, vehicleId).setParameter(2, userId).getResultList();
        return rows.stream().map(r -> SpotCategory.valueOf((String) r)).findFirst();
    }

    /** Verrou pessimiste sur la place (PESSIMISTIC_WRITE) ; faux si elle n'est plus utilisable. */
    public boolean lockUsableSpot(long spotId) {
        return !em.createNativeQuery("SELECT id FROM parking_spot WHERE id = ?1 AND active = TRUE AND deleted_at IS NULL "
                        + "AND status <> 'INDISPONIBLE' FOR UPDATE")
                .setParameter(1, spotId).getResultList().isEmpty();
    }

    public Map<Long, SpotLabel> spotLabels(Collection<Long> spotIds) {
        Map<Long, SpotLabel> labels = new HashMap<>();
        if (spotIds.isEmpty()) {
            return labels;
        }
        List<?> rows = em.createNativeQuery("SELECT s.id, s.number, p.id, p.name, s.category FROM parking_spot s "
                        + "JOIN parking_zone z ON z.id = s.zone_id JOIN parking p ON p.id = z.parking_id WHERE s.id IN (" + in(spotIds) + ")")
                .getResultList();
        for (Object row : rows) {
            Object[] c = (Object[]) row;
            labels.put(((Number) c[0]).longValue(), new SpotLabel(((Number) c[0]).longValue(), (String) c[1],
                    ((Number) c[2]).longValue(), (String) c[3], SpotCategory.valueOf((String) c[4])));
        }
        return labels;
    }

    public List<Long> spotsOfParkings(Collection<Long> parkingIds) {
        if (parkingIds.isEmpty()) {
            return List.of();
        }
        List<?> rows = em.createNativeQuery("SELECT s.id FROM parking_spot s JOIN parking_zone z ON z.id = s.zone_id WHERE z.parking_id IN (" + in(parkingIds) + ")")
                .getResultList();
        return rows.stream().map(r -> ((Number) r).longValue()).toList();
    }

    /** Parkings ouverts aux conducteurs dont le nom contient ce texte (vide : tous), 50 au plus. */
    public List<Long> activeParkings(String name) {
        List<?> rows = em.createNativeQuery("SELECT id FROM parking WHERE active = TRUE AND deleted_at IS NULL "
                        + "AND LOCATE(?1, name) > 0 ORDER BY name")
                .setParameter(1, name).setMaxResults(50).getResultList();
        return rows.stream().map(r -> ((Number) r).longValue()).toList();
    }

    /** Horaires par jour (MON… SUN) ; vide si le parking n'en a pas. */
    public Map<String, List<String>> openingHours(long parkingId) {
        List<?> rows = em.createNativeQuery("SELECT CAST(opening_hours AS CHAR) FROM parking WHERE id = ?1")
                .setParameter(1, parkingId).getResultList();
        return OpeningHours.fromJson(rows.isEmpty() || rows.get(0) == null ? null : String.valueOf(rows.get(0)));
    }

    /** Parmi ces réservations, celles dont le prix ou la pénalité est déjà réglé (settled_key, M8). */
    public Set<Long> settled(Collection<Long> reservationIds) {
        if (reservationIds.isEmpty()) {
            return Set.of();
        }
        List<?> rows = em.createNativeQuery("SELECT DISTINCT reservation_id FROM payment WHERE settled_key IS NOT NULL "
                        + "AND reservation_id IN (" + in(reservationIds) + ")")
                .getResultList();
        return rows.stream().map(r -> ((Number) r).longValue()).collect(java.util.stream.Collectors.toSet());
    }

    public Map<Long, String> plates(Collection<Long> vehicleIds) {
        Map<Long, String> plates = new HashMap<>();
        if (vehicleIds.isEmpty()) {
            return plates;
        }
        for (Object row : em.createNativeQuery("SELECT id, plate FROM vehicle WHERE id IN (" + in(vehicleIds) + ")").getResultList()) {
            Object[] c = (Object[]) row;
            plates.put(((Number) c[0]).longValue(), (String) c[1]);
        }
        return plates;
    }

    /** Profil demandé, sinon le profil par défaut. */
    public Weights weights(String profile) {
        List<?> rows = em.createNativeQuery("SELECT name, w_distance, w_price, w_category, w_walking FROM scoring_profile "
                        + "WHERE name = ?1 OR is_default = TRUE ORDER BY name = ?1 DESC")
                .setParameter(1, profile == null ? "" : profile).setMaxResults(1).getResultList();
        Object[] c = (Object[]) rows.get(0);
        return new Weights((String) c[0], dbl(c[1]), dbl(c[2]), dbl(c[3]), dbl(c[4]));
    }

    public List<String> profiles() {
        return em.createNativeQuery("SELECT name FROM scoring_profile ORDER BY is_default DESC, id").getResultList()
                .stream().map(String::valueOf).toList();
    }

    /** Liste d'identifiants pour IN (...) : des nombres seulement, donc sans risque d'injection SQL. */
    private static String in(Collection<Long> ids) {
        return ids.stream().map(String::valueOf).collect(java.util.stream.Collectors.joining(","));
    }

    private static double dbl(Object value) {
        return value instanceof BigDecimal d ? d.doubleValue() : ((Number) value).doubleValue();
    }
}
