package ma.emsi.smartpark.parking.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import ma.emsi.smartpark.contract.ParkingStructureService;
import ma.emsi.smartpark.contract.dto.OccupancySnapshot;
import ma.emsi.smartpark.contract.dto.ParkingSummary;
import ma.emsi.smartpark.contract.dto.ZoneSummary;
import ma.emsi.smartpark.parking.model.StaffRole;
import ma.emsi.smartpark.parking.repository.ParkingRepository;
import ma.emsi.smartpark.parking.repository.ParkingStaffRepository;
import ma.emsi.smartpark.parking.repository.ParkingZoneRepository;

/** Implémentation du contrat ParkingStructureService : zones, personnel et occupation, pour les autres modules. */
@ApplicationScoped
@Transactional(Transactional.TxType.SUPPORTS)
public class ParkingStructureServiceImpl implements ParkingStructureService {

    @Inject
    private ParkingRepository parkings;

    @Inject
    private ParkingZoneRepository zones;

    @Inject
    private ParkingStaffRepository staff;

    @Inject
    private ParkingService parkingService;

    @Override
    public Optional<Long> parkingIdOfZone(long zoneId) {
        return zones.findAnyById(zoneId).map(z -> z.getParking().getId());
    }

    @Override
    public List<ZoneSummary> activeZones(long parkingId) {
        return zones.findActiveByParking(parkingId).stream()
                .map(z -> new ZoneSummary(z.getId(), parkingId, z.getCode(), z.getLabel(), z.getFloor()))
                .toList();
    }

    @Override
    public List<ParkingSummary> allParkings() {
        return parkings.search(null, null, null, 0, 10_000).stream()
                .map(p -> parkingService.summary(p, null))
                .toList();
    }

    @Override
    public List<Long> activeParkingIds() {
        return parkings.findActiveIds();
    }

    @Override
    public Set<Long> managerIds(long parkingId) {
        return new HashSet<>(staff.findUserIds(parkingId, StaffRole.MANAGER));
    }

    @Override
    public Optional<OccupancySnapshot> occupancy(long parkingId) {
        return parkings.occupancy(parkingId);
    }
}
