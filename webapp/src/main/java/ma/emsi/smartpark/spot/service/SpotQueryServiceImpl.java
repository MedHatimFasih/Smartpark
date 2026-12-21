package ma.emsi.smartpark.spot.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import java.util.List;
import java.util.Optional;
import ma.emsi.smartpark.common.enums.SpotCategory;
import ma.emsi.smartpark.common.enums.SpotStatus;
import ma.emsi.smartpark.contract.ParkingStructureService;
import ma.emsi.smartpark.contract.SpotQueryService;
import ma.emsi.smartpark.contract.dto.SpotSummary;
import ma.emsi.smartpark.contract.dto.ZoneSummary;
import ma.emsi.smartpark.spot.model.Spot;
import ma.emsi.smartpark.spot.repository.SpotRepository;

/** Implémentation du contrat SpotQueryService. Lecture seule, sans contrôle de rôle (appelé par d'autres modules). */
@ApplicationScoped
@Transactional(Transactional.TxType.SUPPORTS)
public class SpotQueryServiceImpl implements SpotQueryService {

    @Inject
    private SpotRepository spots;

    @Inject
    private ParkingStructureService structure;

    @Override
    public Optional<SpotSummary> findById(long spotId) {
        return spots.findById(spotId).map(s -> toSummary(s, structure.parkingIdOfZone(s.getZoneId()).orElse(0L)));
    }

    @Override
    public List<SpotSummary> findByParking(long parkingId, SpotCategory category) {
        List<Long> zoneIds = zoneIds(parkingId);
        return spots.findActiveByZones(zoneIds, category, null).stream().map(s -> toSummary(s, parkingId)).toList();
    }

    @Override
    public List<SpotSummary> findByZone(long zoneId) {
        long parkingId = structure.parkingIdOfZone(zoneId).orElse(0L);
        return spots.findActiveByZones(List.of(zoneId), null, null).stream().map(s -> toSummary(s, parkingId)).toList();
    }

    @Override
    public int countFree(long parkingId, SpotCategory category) {
        return (int) spots.countActiveByZones(zoneIds(parkingId), category, SpotStatus.LIBRE);
    }

    private List<Long> zoneIds(long parkingId) {
        return structure.activeZones(parkingId).stream().map(ZoneSummary::id).toList();
    }

    static SpotSummary toSummary(Spot s, long parkingId) {
        return new SpotSummary(s.getId(), parkingId, s.getZoneId(), s.getNumber(), s.getCategory(), s.getStatus(),
                s.getWalkingMeters(), s.isActive() && s.getDeletedAt() == null);
    }
}
