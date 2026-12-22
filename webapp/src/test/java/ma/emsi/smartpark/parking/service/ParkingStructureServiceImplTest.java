package ma.emsi.smartpark.parking.service;

import static ma.emsi.smartpark.TestUser.withId;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import ma.emsi.smartpark.contract.dto.ParkingSummary;
import ma.emsi.smartpark.contract.dto.ZoneSummary;
import ma.emsi.smartpark.parking.model.Parking;
import ma.emsi.smartpark.parking.model.ParkingZone;
import ma.emsi.smartpark.parking.model.StaffRole;
import ma.emsi.smartpark.parking.repository.ParkingRepository;
import ma.emsi.smartpark.parking.repository.ParkingStaffRepository;
import ma.emsi.smartpark.parking.repository.ParkingZoneRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** Contrat utilisé par les autres modules pour lire les zones et le personnel. */
@ExtendWith(MockitoExtension.class)
class ParkingStructureServiceImplTest {

    @Mock
    private ParkingRepository parkings;
    @Mock
    private ParkingZoneRepository zones;
    @Mock
    private ParkingStaffRepository staff;
    @Mock
    private ParkingService parkingService;

    @InjectMocks
    private ParkingStructureServiceImpl service;

    @Test
    void readsZonesParkingsAndManagers() {
        Parking parking = withId(new Parking("P", "Rue", BigDecimal.ONE, BigDecimal.ONE, null, 1L), 5);
        ParkingZone zone = withId(new ParkingZone(parking, "A", "Zone A", -1), 2);
        ParkingSummary summary = new ParkingSummary(5, "P", "Rue", 1, 1, 3);
        when(zones.findAnyById(2)).thenReturn(Optional.of(zone));
        when(zones.findActiveByParking(5)).thenReturn(List.of(zone));
        when(staff.findUserIds(5, StaffRole.MANAGER)).thenReturn(List.of(2L, 3L));
        when(parkings.search(null, null, null, 0, 10_000)).thenReturn(List.of(parking));
        when(parkingService.summary(parking, null)).thenReturn(summary);

        assertEquals(Optional.of(5L), service.parkingIdOfZone(2));
        assertTrue(service.parkingIdOfZone(9).isEmpty());
        assertEquals(List.of(new ZoneSummary(2, 5, "A", "Zone A", -1)), service.activeZones(5));
        assertEquals(Set.of(2L, 3L), service.managerIds(5));
        assertEquals(List.of(summary), service.allParkings());
    }
}
