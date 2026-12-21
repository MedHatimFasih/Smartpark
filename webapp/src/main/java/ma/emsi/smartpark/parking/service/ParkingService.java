package ma.emsi.smartpark.parking.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import ma.emsi.smartpark.common.enums.RoleName;
import ma.emsi.smartpark.common.enums.SpotCategory;
import ma.emsi.smartpark.common.error.BusinessException;
import ma.emsi.smartpark.common.persistence.EntityManagers;
import ma.emsi.smartpark.common.security.AccessGuard;
import ma.emsi.smartpark.common.validation.RequestValidator;
import ma.emsi.smartpark.contract.ReservationQueryService;
import ma.emsi.smartpark.contract.SpotQueryService;
import ma.emsi.smartpark.contract.UserContext;
import ma.emsi.smartpark.contract.dto.OccupancySnapshot;
import ma.emsi.smartpark.contract.dto.ParkingSummary;
import ma.emsi.smartpark.parking.model.Parking;
import ma.emsi.smartpark.parking.model.ParkingZone;
import ma.emsi.smartpark.parking.repository.ParkingRepository;
import ma.emsi.smartpark.parking.repository.ParkingZoneRepository;
import ma.emsi.smartpark.parking.service.dto.ParkingRequest;

/**
 * Règles de gestion des parkings (M2).
 * Seul l'administrateur crée, désactive ou supprime ; le gestionnaire modifie seulement ses parkings ;
 * le conducteur ne voit que les parkings actifs.
 */
@ApplicationScoped
@Transactional
public class ParkingService {

    /** Filtre de statut de la liste. */
    public enum StatusFilter { ALL, ACTIVE, INACTIVE }

    @Inject
    private ParkingRepository parkings;

    @Inject
    private ParkingZoneRepository zones;

    @Inject
    private AccessGuard guard;

    @Inject
    private UserContext userContext;

    @Inject
    private RequestValidator validator;

    @Inject
    private SpotQueryService spots;

    @Inject
    private ReservationQueryService reservations;

    /** Parkings visibles par l'utilisateur connecté, filtrés par texte et statut. */
    @Transactional(Transactional.TxType.SUPPORTS)
    public List<Parking> list(String text, StatusFilter status, int page, int size) {
        Scope scope = scope();
        return parkings.search(text, activeFilter(scope, status), scope.ids, page, size);
    }

    @Transactional(Transactional.TxType.SUPPORTS)
    public long count(String text, StatusFilter status) {
        Scope scope = scope();
        return parkings.count(text, activeFilter(scope, status), scope.ids);
    }

    /** Parking visible par l'utilisateur, sinon 404 (on ne révèle pas l'existence d'un parking hors périmètre). */
    @Transactional(Transactional.TxType.SUPPORTS)
    public Parking get(long id) {
        Parking parking = parkings.findById(id).orElseThrow(() -> BusinessException.notFound("Parking introuvable"));
        RoleName role = guard.currentRole();
        boolean visible = switch (role) {
            case ADMIN -> true;
            case MANAGER, AGENT -> guard.canAccessParking(id);
            case DRIVER -> parking.isActive();
        };
        if (!visible) {
            throw BusinessException.notFound("Parking introuvable");
        }
        return parking;
    }

    /** Création par l'administrateur, avec une première zone « A » : un parking contient au moins une zone. */
    public Parking create(ParkingRequest request) {
        guard.requireRole(RoleName.ADMIN);
        validator.validate(request);
        Parking parking = parkings.save(new Parking(request.name().trim(), request.address().trim(),
                request.latitude(), request.longitude(), OpeningHours.toJson(request.openingHours()),
                guard.currentUserId()));
        // Inactif tant qu'aucune place n'existe : la capacité doit être cohérente avant l'ouverture.
        parking.setActive(false);
        zones.save(new ParkingZone(parking, "A", "Zone A", 0));
        return parking;
    }

    /** Modification par l'administrateur ou un gestionnaire du parking. */
    public Parking update(long id, ParkingRequest request) {
        requireEditor(id);
        validator.validate(request);
        Parking parking = parkings.findById(id).orElseThrow(() -> BusinessException.notFound("Parking introuvable"));
        EntityManagers.checkVersion(request.version(), parking.getVersion());
        parking.update(request.name().trim(), request.address().trim(), request.latitude(), request.longitude(),
                OpeningHours.toJson(request.openingHours()));
        parkings.flush();
        return parking;
    }

    /**
     * Activation ou désactivation (administrateur).
     * Activer demande au moins une place active ; désactiver ne touche pas aux réservations en cours.
     */
    public Parking setActive(long id, boolean active) {
        guard.requireRole(RoleName.ADMIN);
        Parking parking = parkings.findByIdForUpdate(id).orElseThrow(() -> BusinessException.notFound("Parking introuvable"));
        if (active && capacity(id).capacity() == 0) {
            throw BusinessException.conflict("PARKING_EMPTY", "Impossible d'ouvrir un parking sans place active");
        }
        parking.setActive(active);
        parkings.flush();
        return parking;
    }

    /** Suppression logique (administrateur), refusée tant qu'une place est réservée ou occupée. */
    public void delete(long id) {
        guard.requireRole(RoleName.ADMIN);
        Parking parking = parkings.findByIdForUpdate(id).orElseThrow(() -> BusinessException.notFound("Parking introuvable"));
        OccupancySnapshot capacity = capacity(id);
        if (capacity.reserved() + capacity.occupied() > 0) {
            throw BusinessException.conflict("PARKING_IN_USE", "Des places sont encore réservées ou occupées");
        }
        if (spots.findByParking(id, null).stream().anyMatch(s -> reservations.findActiveBySpot(s.id()).isPresent())) {
            throw BusinessException.conflict("PARKING_RESERVED", "Des réservations à venir existent dans ce parking");
        }
        parking.markDeleted();
        parkings.flush();
    }

    /** Compteurs de places actives (vue v_parking_capacity). */
    @Transactional(Transactional.TxType.SUPPORTS)
    public OccupancySnapshot capacity(long parkingId) {
        return parkings.occupancy(parkingId).orElse(new OccupancySnapshot(parkingId, 0, 0, 0, 0, 0));
    }

    /** Parkings actifs dans un rayon, du plus proche au plus loin. category : places libres de cette catégorie. */
    @Transactional(Transactional.TxType.SUPPORTS)
    public List<ParkingSummary> nearby(double latitude, double longitude, int radiusMeters, SpotCategory category) {
        if (latitude < -90 || latitude > 90 || longitude < -180 || longitude > 180) {
            throw new BusinessException(400, "VALIDATION_ERROR", "Coordonnées GPS invalides");
        }
        if (radiusMeters <= 0 || radiusMeters > 50_000) {
            throw new BusinessException(400, "VALIDATION_ERROR", "Le rayon doit être compris entre 1 et 50 000 m");
        }
        double dLat = GeoDistance.latitudeDelta(radiusMeters);
        double dLon = GeoDistance.longitudeDelta(radiusMeters, latitude);
        return parkings.findActiveInBox(
                        BigDecimal.valueOf(latitude - dLat), BigDecimal.valueOf(latitude + dLat),
                        BigDecimal.valueOf(longitude - dLon), BigDecimal.valueOf(longitude + dLon)).stream()
                .map(p -> Map.entry(p, GeoDistance.meters(latitude, longitude,
                        p.getLatitude().doubleValue(), p.getLongitude().doubleValue())))
                .filter(e -> e.getValue() <= radiusMeters)
                .sorted(Comparator.comparingDouble(Map.Entry::getValue))
                .map(e -> summary(e.getKey(), category))
                .filter(s -> category == null || s.freeSpots() > 0)
                .toList();
    }

    /** Résumé partagé avec les autres modules (contrat ParkingQueryService). */
    @Transactional(Transactional.TxType.SUPPORTS)
    public ParkingSummary summary(Parking parking, SpotCategory category) {
        int free = category == null
                ? capacity(parking.getId()).free()
                : spots.countFree(parking.getId(), category);
        return new ParkingSummary(parking.getId(), parking.getName(), parking.getAddress(),
                parking.getLatitude().doubleValue(), parking.getLongitude().doubleValue(), free);
    }

    /** Administrateur, ou gestionnaire affecté au parking. */
    public void requireEditor(long parkingId) {
        guard.requireRole(RoleName.ADMIN, RoleName.MANAGER);
        guard.requireParkingAccess(parkingId);
    }

    private Scope scope() {
        return switch (guard.currentRole()) {
            case ADMIN -> new Scope(false, null);
            case MANAGER, AGENT -> new Scope(false, userContext.assignedParkingIds());
            case DRIVER -> new Scope(true, null);
        };
    }

    /** Le conducteur ne voit que les parkings actifs, quel que soit le filtre demandé. */
    private static Boolean activeFilter(Scope scope, StatusFilter status) {
        if (scope.onlyActive) {
            return Boolean.TRUE;
        }
        if (status == null || status == StatusFilter.ALL) {
            return null;
        }
        return status == StatusFilter.ACTIVE;
    }

    private record Scope(boolean onlyActive, Set<Long> ids) {
    }
}
