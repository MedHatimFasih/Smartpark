package ma.emsi.smartpark.spot.service;

import static ma.emsi.smartpark.TestUser.withId;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;
import ma.emsi.smartpark.common.enums.SpotCategory;
import ma.emsi.smartpark.common.enums.SpotStatus;
import ma.emsi.smartpark.contract.ParkingStructureService;
import ma.emsi.smartpark.contract.dto.SpotSummary;
import ma.emsi.smartpark.contract.dto.ZoneSummary;
import ma.emsi.smartpark.spot.model.Spot;
import ma.emsi.smartpark.spot.repository.SpotRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** Contrat utilisé par les autres modules pour lire les places. */
@ExtendWith(MockitoExtension.class)
class SpotQueryServiceImplTest {

    @Mock
    private SpotRepository spots;
    @Mock
    private ParkingStructureService structure;

    @InjectMocks
    private SpotQueryServiceImpl service;

    @Test
    void summariesKeepTheParkingAndHideNothing() {
        Spot spot = withId(new Spot(2L, "A01", SpotCategory.PMR, 10), 7);
        SpotSummary expected = new SpotSummary(7, 5, 2, "A01", SpotCategory.PMR, SpotStatus.LIBRE, 10, true);
        when(structure.parkingIdOfZone(2)).thenReturn(Optional.of(5L));
        when(structure.activeZones(5)).thenReturn(List.of(new ZoneSummary(2, 5, "A", "Zone A", 0)));
        when(spots.findById(7)).thenReturn(Optional.of(spot));
        when(spots.findActiveByZones(List.of(2L), null, null)).thenReturn(List.of(spot));
        when(spots.countActiveByZones(List.of(2L), SpotCategory.PMR, SpotStatus.LIBRE)).thenReturn(1L);

        assertEquals(expected, service.findById(7).orElseThrow());
        assertEquals(List.of(expected), service.findByZone(2));
        assertEquals(List.of(expected), service.findByParking(5, null));
        assertEquals(1, service.countFree(5, SpotCategory.PMR));
        spot.markDeleted();
        assertFalse(service.findById(7).orElseThrow().active()); // place retirée : signalée inactive
    }
}
