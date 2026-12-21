package ma.emsi.smartpark.spot.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import ma.emsi.smartpark.common.enums.RoleName;
import ma.emsi.smartpark.common.enums.SpotCategory;
import ma.emsi.smartpark.common.enums.SpotStatus;
import ma.emsi.smartpark.common.error.BusinessException;
import ma.emsi.smartpark.common.persistence.EntityManagers;
import ma.emsi.smartpark.common.security.AccessGuard;
import ma.emsi.smartpark.common.validation.RequestValidator;
import ma.emsi.smartpark.contract.ParkingStructureService;
import ma.emsi.smartpark.contract.ReservationQueryService;
import ma.emsi.smartpark.contract.SpotCommandService;
import ma.emsi.smartpark.spot.model.Spot;
import ma.emsi.smartpark.spot.repository.SpotRepository;
import ma.emsi.smartpark.spot.service.dto.GenerateSpotsRequest;
import ma.emsi.smartpark.spot.service.dto.SpotRequest;

/**
 * Création, modification et désactivation des places (contrat SpotCommandService).
 * Administrateur ou gestionnaire du parking de la zone. Numéro unique dans la zone.
 */
@ApplicationScoped
@Transactional
public class SpotCommandServiceImpl implements SpotCommandService {

    @Inject
    private SpotRepository spots;

    @Inject
    private ParkingStructureService structure;

    @Inject
    private ReservationQueryService reservations;

    @Inject
    private AccessGuard guard;

    @Inject
    private RequestValidator validator;

    @Override
    public long create(long zoneId, String number, SpotCategory category, int walkingMeters) {
        validator.validate(new SpotRequest(zoneId, number, category, walkingMeters, null));
        requireEditorOfZone(zoneId);
        String clean = number.trim().toUpperCase();
        if (spots.numberExists(zoneId, clean, null)) {
            throw BusinessException.conflict("SPOT_NUMBER_TAKEN", "Le numéro " + clean + " existe déjà dans cette zone");
        }
        return spots.save(new Spot(zoneId, clean, category, walkingMeters)).getId();
    }

    @Override
    public void update(long spotId, String number, SpotCategory category, int walkingMeters, Integer version) {
        Spot spot = activeSpot(spotId);
        validator.validate(new SpotRequest(spot.getZoneId(), number, category, walkingMeters, version));
        requireEditorOfZone(spot.getZoneId());
        EntityManagers.checkVersion(version, spot.getVersion());
        String clean = number.trim().toUpperCase();
        if (spots.numberExists(spot.getZoneId(), clean, spotId)) {
            throw BusinessException.conflict("SPOT_NUMBER_TAKEN", "Le numéro " + clean + " existe déjà dans cette zone");
        }
        spot.update(clean, category, walkingMeters);
        spots.flush();
    }

    @Override
    public void deactivate(long spotId) {
        Spot spot = spots.findByIdForUpdate(spotId).filter(Spot::isActive)
                .orElseThrow(() -> BusinessException.notFound("Place introuvable"));
        requireEditorOfZone(spot.getZoneId());
        requireIdle(spot);
        if (spots.countActiveByZones(List.of(spot.getZoneId()), null, null) <= 1) {
            throw BusinessException.conflict("LAST_SPOT", "Une zone doit garder au moins une place");
        }
        spot.markDeleted();
        spots.flush();
    }

    @Override
    public int generate(long zoneId, String prefix, int count, SpotCategory category) {
        validator.validate(new GenerateSpotsRequest(zoneId, prefix, count, category));
        requireEditorOfZone(zoneId);
        String clean = prefix.trim().toUpperCase();
        Set<String> taken = new HashSet<>(spots.numbersOfZone(zoneId));
        int created = 0;
        for (int i = 1; created < count && i <= 999; i++) {
            String number = clean + (i < 10 ? "0" + i : String.valueOf(i));
            if (number.length() <= 10 && taken.add(number.toLowerCase())) {
                spots.save(new Spot(zoneId, number, category, 0));
                created++;
            }
        }
        return created;
    }

    @Override
    public void deactivateAllInZone(long zoneId) {
        requireEditorOfZone(zoneId);
        List<Spot> list = spots.findActiveByZones(List.of(zoneId), null, null);
        for (Spot spot : list) {
            requireIdle(spot);
        }
        list.forEach(Spot::markDeleted);
        spots.flush();
    }

    /** Parking de la zone, après contrôle des droits : administrateur ou gestionnaire affecté. */
    public long requireEditorOfZone(long zoneId) {
        long parkingId = structure.parkingIdOfZone(zoneId).orElseThrow(() -> BusinessException.notFound("Zone introuvable"));
        guard.requireRole(RoleName.ADMIN, RoleName.MANAGER);
        guard.requireParkingAccess(parkingId);
        return parkingId;
    }

    private Spot activeSpot(long spotId) {
        return spots.findById(spotId).filter(Spot::isActive).orElseThrow(() -> BusinessException.notFound("Place introuvable"));
    }

    private void requireIdle(Spot spot) {
        if (spot.getStatus() == SpotStatus.RESERVEE || spot.getStatus() == SpotStatus.OCCUPEE) {
            throw BusinessException.conflict("SPOT_IN_USE", "La place " + spot.getNumber() + " est réservée ou occupée");
        }
        // Réservation à venir : la place est encore LIBRE, M5 seul le sait
        if (reservations.findActiveBySpot(spot.getId()).isPresent()) {
            throw BusinessException.conflict("SPOT_RESERVED", "La place " + spot.getNumber() + " a une réservation à venir");
        }
    }
}
