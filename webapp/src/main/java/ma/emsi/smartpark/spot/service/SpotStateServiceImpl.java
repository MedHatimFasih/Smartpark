package ma.emsi.smartpark.spot.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Event;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import java.time.Instant;
import ma.emsi.smartpark.common.enums.SpotStatus;
import ma.emsi.smartpark.common.enums.StatusSource;
import ma.emsi.smartpark.common.error.BusinessException;
import ma.emsi.smartpark.common.security.AccessGuard;
import ma.emsi.smartpark.contract.ParkingStructureService;
import ma.emsi.smartpark.contract.SpotStateService;
import ma.emsi.smartpark.contract.event.SpotStatusChanged;
import ma.emsi.smartpark.spot.model.Spot;
import ma.emsi.smartpark.spot.model.SpotStatusHistory;
import ma.emsi.smartpark.spot.repository.SpotRepository;
import ma.emsi.smartpark.spot.repository.SpotStatusHistoryRepository;

/**
 * Seul endroit qui change l'état d'une place (contrat SpotStateService, utilisé par M5, M7 et M3 lui-même).
 * Dans une transaction : verrou sur la place, contrôle de la transition, historique, puis événement
 * SpotStatusChanged diffusé par WebSocket après le commit (M4).
 */
@ApplicationScoped
@Transactional
public class SpotStateServiceImpl implements SpotStateService {

    @Inject
    private SpotRepository spots;

    @Inject
    private SpotStatusHistoryRepository history;

    @Inject
    private ParkingStructureService structure;

    @Inject
    private AccessGuard guard;

    @Inject
    private Event<SpotStatusChanged> events;

    @Override
    public void changeStatus(long spotId, SpotStatus target, StatusSource source, String reason) {
        if (target == null || source == null) {
            throw new BusinessException(400, "VALIDATION_ERROR", "État cible et source obligatoires");
        }
        if (reason != null && reason.length() > 255) {
            throw new BusinessException(400, "VALIDATION_ERROR", "Motif : 255 caractères au plus");
        }
        Spot spot = spots.findByIdForUpdate(spotId).orElseThrow(() -> BusinessException.notFound("Place introuvable"));
        if (!spot.isActive()) {
            throw BusinessException.conflict("SPOT_INACTIVE", "Cette place est désactivée");
        }
        SpotStatus old = spot.getStatus();
        if (!SpotTransitions.isAllowed(old, target, source)) {
            throw BusinessException.conflict("INVALID_TRANSITION",
                    "Transition interdite : " + old + " → " + target + " (source " + source + ")");
        }
        spot.applyStatus(target);
        history.add(new SpotStatusHistory(spot, old, target, source, reason, guard.currentUserIdOrNull()));
        spots.flush();
        long parkingId = structure.parkingIdOfZone(spot.getZoneId()).orElse(0L);
        events.fire(new SpotStatusChanged(spotId, parkingId, old, target, source, Instant.now()));
    }
}
