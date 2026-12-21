package ma.emsi.smartpark.parking.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import java.util.List;
import java.util.Optional;
import ma.emsi.smartpark.common.enums.SpotCategory;
import ma.emsi.smartpark.contract.ParkingQueryService;
import ma.emsi.smartpark.contract.SpotQueryService;
import ma.emsi.smartpark.contract.dto.ParkingSummary;
import ma.emsi.smartpark.contract.dto.SpotSummary;
import ma.emsi.smartpark.parking.repository.ParkingRepository;

/** Implémentation du contrat ParkingQueryService pour M5 et M10. Lecture seule, sans contrôle de rôle. */
@ApplicationScoped
@Transactional(Transactional.TxType.SUPPORTS)
public class ParkingQueryServiceImpl implements ParkingQueryService {

    @Inject
    private ParkingRepository parkings;

    @Inject
    private ParkingService parkingService;

    @Inject
    private SpotQueryService spots;

    @Override
    public Optional<ParkingSummary> findById(long parkingId) {
        return parkings.findById(parkingId).map(p -> parkingService.summary(p, null));
    }

    @Override
    public List<ParkingSummary> findNearby(double latitude, double longitude, int radiusMeters, SpotCategory category) {
        return parkingService.nearby(latitude, longitude, radiusMeters, category);
    }

    @Override
    public List<SpotSummary> findSpots(long parkingId) {
        return spots.findByParking(parkingId, null);
    }
}
