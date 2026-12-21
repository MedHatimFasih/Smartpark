package ma.emsi.smartpark.spot.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.transaction.Transactional;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import ma.emsi.smartpark.common.api.UserRef;
import ma.emsi.smartpark.common.enums.RoleName;
import ma.emsi.smartpark.common.enums.SpotCategory;
import ma.emsi.smartpark.common.enums.SpotStatus;
import ma.emsi.smartpark.common.enums.StatusSource;
import ma.emsi.smartpark.common.error.BusinessException;
import ma.emsi.smartpark.common.security.AccessGuard;
import ma.emsi.smartpark.common.validation.RequestValidator;
import ma.emsi.smartpark.contract.ParkingQueryService;
import ma.emsi.smartpark.contract.ParkingStructureService;
import ma.emsi.smartpark.contract.ReservationQueryService;
import ma.emsi.smartpark.contract.SpotStateService;
import ma.emsi.smartpark.contract.dto.ZoneSummary;
import ma.emsi.smartpark.spot.model.Spot;
import ma.emsi.smartpark.spot.model.SpotStatusHistory;
import ma.emsi.smartpark.spot.repository.SpotRepository;
import ma.emsi.smartpark.spot.repository.SpotStatusHistoryRepository;
import ma.emsi.smartpark.spot.service.dto.ReasonRequest;

/**
 * Consultation des places et maintenance (M3).
 * Plan des places, historique et maintenance : administrateur, gestionnaire et agent de leurs parkings
 * (la maintenance est réservée à l'administrateur et au gestionnaire). Disponibilité : tout utilisateur connecté.
 */
@ApplicationScoped
@Transactional
public class SpotService {

    /** Disponibilité d'une zone pour une catégorie. */
    public record Availability(long zoneId, String zoneCode, String zoneLabel, SpotCategory category, int free, int total) {
    }

    @Inject
    private SpotRepository spots;

    @Inject
    private SpotStatusHistoryRepository history;

    @Inject
    private SpotStateService stateService;

    @Inject
    private ParkingStructureService structure;

    @Inject
    private ParkingQueryService parkingQuery;

    @Inject
    private ReservationQueryService reservations;

    @Inject
    private AccessGuard guard;

    @Inject
    private RequestValidator validator;

    @PersistenceContext(unitName = "smartparkPU")
    private EntityManager em;

    /** Places actives d'un parking, filtrées (zoneId, status, category peuvent être null). */
    @Transactional(Transactional.TxType.SUPPORTS)
    public List<Spot> list(long parkingId, Long zoneId, SpotStatus status, SpotCategory category) {
        requireStaff(parkingId);
        List<Long> zoneIds = zones(parkingId).stream().map(ZoneSummary::id)
                .filter(id -> zoneId == null || id.equals(zoneId)).toList();
        return spots.findActiveByZones(zoneIds, category, status);
    }

    @Transactional(Transactional.TxType.SUPPORTS)
    public List<ZoneSummary> zones(long parkingId) {
        return structure.activeZones(parkingId);
    }

    @Transactional(Transactional.TxType.SUPPORTS)
    public Spot get(long spotId) {
        Spot spot = spots.findById(spotId).filter(Spot::isActive)
                .orElseThrow(() -> BusinessException.notFound("Place introuvable"));
        requireStaff(parkingOf(spot));
        return spot;
    }

    @Transactional(Transactional.TxType.SUPPORTS)
    public long parkingOf(Spot spot) {
        return structure.parkingIdOfZone(spot.getZoneId()).orElseThrow(() -> BusinessException.notFound("Zone introuvable"));
    }

    /** LIBRE → INDISPONIBLE, décidé par un gestionnaire (ou l'administrateur), motif obligatoire. */
    public Spot startMaintenance(long spotId, ReasonRequest request) {
        return maintenance(spotId, request, SpotStatus.INDISPONIBLE);
    }

    /** INDISPONIBLE → LIBRE (remise en service). */
    public Spot endMaintenance(long spotId, ReasonRequest request) {
        return maintenance(spotId, request, SpotStatus.LIBRE);
    }

    private Spot maintenance(long spotId, ReasonRequest request, SpotStatus target) {
        validator.validate(request);
        Spot spot = spots.findById(spotId).filter(Spot::isActive)
                .orElseThrow(() -> BusinessException.notFound("Place introuvable"));
        guard.requireRole(RoleName.ADMIN, RoleName.MANAGER);
        guard.requireParkingAccess(parkingOf(spot));
        stateService.changeStatus(spotId, target, StatusSource.MANAGER, request.reason().trim());
        return spots.findById(spotId).orElseThrow();
    }

    @Transactional(Transactional.TxType.SUPPORTS)
    public List<SpotStatusHistory> history(long spotId, int max) {
        get(spotId);
        return history.findBySpot(spotId, Math.min(Math.max(max, 1), 500));
    }

    /** Places libres par zone et catégorie, pour tout utilisateur connecté. */
    @Transactional(Transactional.TxType.SUPPORTS)
    public List<Availability> availability(long parkingId) {
        return availability(parkingId, null, null);
    }

    /** Places libres maintenant (sans créneau), ou réservables sur tout le créneau [start, end[ (UTC). */
    @Transactional(Transactional.TxType.SUPPORTS)
    public List<Availability> availability(long parkingId, LocalDateTime start, LocalDateTime end) {
        guard.currentRole(); // 401 sans connexion
        if ((start == null) != (end == null) || start != null && !end.isAfter(start)) {
            throw new BusinessException(400, "VALIDATION_ERROR", "Créneau invalide : start et end ensemble, end après start");
        }
        parkingQuery.findById(parkingId).orElseThrow(() -> BusinessException.notFound("Parking introuvable"));
        List<Availability> rows = new ArrayList<>();
        for (ZoneSummary zone : zones(parkingId)) {
            Map<SpotCategory, int[]> counts = new EnumMap<>(SpotCategory.class);
            List<Spot> list = spots.findActiveByZones(List.of(zone.id()), null, null);
            Set<Long> busy = start == null ? Set.of() : reservations.findBusySpots(list.stream().map(Spot::getId).toList(), start, end);
            for (Spot s : list) {
                int[] c = counts.computeIfAbsent(s.getCategory(), k -> new int[2]);
                c[1]++;
                if (start == null ? s.getStatus() == SpotStatus.LIBRE : s.getStatus() != SpotStatus.INDISPONIBLE && !busy.contains(s.getId())) {
                    c[0]++;
                }
            }
            counts.forEach((category, c) -> rows.add(
                    new Availability(zone.id(), zone.code(), zone.label(), category, c[0], c[1])));
        }
        return rows;
    }

    /** Noms des auteurs (lecture seule de la table user de M1, sans ses classes). */
    @Transactional(Transactional.TxType.SUPPORTS)
    public Map<Long, UserRef> users(Collection<Long> ids) {
        List<Long> clean = ids.stream().filter(java.util.Objects::nonNull).distinct().toList();
        if (clean.isEmpty()) {
            return new HashMap<>(); // pas Map.of() : get(null) y lève une erreur (auteur null = système)
        }
        List<?> rows = em.createNativeQuery("SELECT id, full_name, email FROM user WHERE id IN ("
                + clean.stream().map(String::valueOf).collect(Collectors.joining(",")) + ")").getResultList();
        return rows.stream().map(r -> UserRef.fromRow((Object[]) r))
                .collect(Collectors.toMap(UserRef::getId, Function.identity()));
    }

    /** Codes des capteurs (table sensor de M4, lecture seule SQL, sans ses classes). */
    @Transactional(Transactional.TxType.SUPPORTS)
    public Map<Long, String> sensorCodes(Collection<Long> ids) {
        List<Long> clean = ids.stream().filter(java.util.Objects::nonNull).distinct().toList();
        if (clean.isEmpty()) {
            return Map.of();
        }
        List<?> rows = em.createNativeQuery("SELECT id, code FROM sensor WHERE id IN ("
                + clean.stream().map(String::valueOf).collect(Collectors.joining(",")) + ")").getResultList();
        return rows.stream().map(r -> (Object[]) r)
                .collect(Collectors.toMap(r -> ((Number) r[0]).longValue(), r -> (String) r[1]));
    }

    /** Place active d'un parking par son numéro (déclaration d'incident). */
    @Transactional(Transactional.TxType.SUPPORTS)
    public java.util.Optional<Spot> findByNumber(long parkingId, String number) {
        if (number == null || number.isBlank()) {
            return java.util.Optional.empty();
        }
        return list(parkingId, null, null, null).stream()
                .filter(s -> s.getNumber().equalsIgnoreCase(number.trim())).findFirst();
    }

    /** Places par identifiant (affichage du numéro). */
    @Transactional(Transactional.TxType.SUPPORTS)
    public Map<Long, Spot> spotsById(Collection<Long> ids) {
        return ids.stream().filter(java.util.Objects::nonNull).distinct()
                .map(id -> spots.findById(id).orElse(null)).filter(java.util.Objects::nonNull)
                .collect(Collectors.toMap(Spot::getId, Function.identity()));
    }

    /** Administrateur, ou gestionnaire / agent affecté au parking. */
    public void requireStaff(long parkingId) {
        guard.requireRole(RoleName.ADMIN, RoleName.MANAGER, RoleName.AGENT);
        guard.requireParkingAccess(parkingId);
    }
}
