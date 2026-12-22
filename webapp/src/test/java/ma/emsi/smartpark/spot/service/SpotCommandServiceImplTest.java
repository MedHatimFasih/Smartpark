package ma.emsi.smartpark.spot.service;

import static ma.emsi.smartpark.TestUser.code;
import static ma.emsi.smartpark.TestUser.withId;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;
import ma.emsi.smartpark.TestUser;
import ma.emsi.smartpark.common.enums.RoleName;
import ma.emsi.smartpark.common.enums.SpotCategory;
import ma.emsi.smartpark.common.enums.SpotStatus;
import ma.emsi.smartpark.common.validation.RequestValidator;
import ma.emsi.smartpark.contract.ParkingStructureService;
import ma.emsi.smartpark.contract.ReservationQueryService;
import ma.emsi.smartpark.contract.dto.ReservationSummary;
import ma.emsi.smartpark.spot.model.Spot;
import ma.emsi.smartpark.spot.repository.SpotRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** Création, modification et retrait des places. */
@ExtendWith(MockitoExtension.class)
class SpotCommandServiceImplTest {

    @Mock
    private SpotRepository spots;
    @Mock
    private ParkingStructureService structure;
    @Mock
    private ReservationQueryService reservations;
    @Mock
    private RequestValidator validator;

    @InjectMocks
    private SpotCommandServiceImpl service;

    private final TestUser user = new TestUser();
    private final Spot spot = withId(new Spot(2L, "A01", SpotCategory.STANDARD, 10), 7);

    @BeforeEach
    void connect() {
        user.connectTo(service);
        user.is(RoleName.MANAGER, 5L);
        lenient().when(structure.parkingIdOfZone(2)).thenReturn(Optional.of(5L));
        lenient().when(spots.findById(7)).thenReturn(Optional.of(spot));
        lenient().when(spots.findByIdForUpdate(7)).thenReturn(Optional.of(spot));
    }

    @Test
    void spotNumberIsUniqueInItsZone() {
        when(spots.save(any())).thenAnswer(call -> withId(call.<Spot>getArgument(0), 8));
        assertEquals(8, service.create(2, " b02 ", SpotCategory.PMR, 5));
        when(spots.numberExists(2, "B02", null)).thenReturn(true);
        assertEquals("SPOT_NUMBER_TAKEN", code(() -> service.create(2, "b02", SpotCategory.PMR, 5)));
        when(spots.numberExists(2, "B02", 7L)).thenReturn(true);
        assertEquals("SPOT_NUMBER_TAKEN", code(() -> service.update(7, "B02", SpotCategory.PMR, 5, 0)));
        assertEquals("A01", spot.getNumber());
    }

    @Test
    void updateRefusesOldData() {
        assertEquals("STALE_DATA", code(() -> service.update(7, "A09", SpotCategory.MOTO, 3, 4)));
        service.update(7, "a09", SpotCategory.MOTO, 3, 0);
        assertEquals("A09", spot.getNumber());
        assertEquals(SpotCategory.MOTO, spot.getCategory());
    }

    @Test
    void usedReservedOrLastSpotCannotBeRemoved() {
        spot.applyStatus(SpotStatus.OCCUPEE);
        assertEquals("SPOT_IN_USE", code(() -> service.deactivate(7)));
        spot.applyStatus(SpotStatus.LIBRE);
        when(reservations.findActiveBySpot(7)).thenReturn(Optional.of(mock(ReservationSummary.class)), Optional.empty());
        assertEquals("SPOT_RESERVED", code(() -> service.deactivate(7)));
        when(spots.countActiveByZones(List.of(2L), null, null)).thenReturn(1L, 2L);
        assertEquals("LAST_SPOT", code(() -> service.deactivate(7)));
        assertTrue(spot.isActive());
        service.deactivate(7);
        assertFalse(spot.isActive());
        assertEquals("NOT_FOUND", code(() -> service.deactivate(7)));
    }

    @Test
    void generatedNumbersSkipExistingOnes() {
        when(spots.numbersOfZone(2)).thenReturn(List.of("a02"));
        assertEquals(3, service.generate(2, "a", 3, SpotCategory.STANDARD));
        ArgumentCaptor<Spot> saved = ArgumentCaptor.forClass(Spot.class);
        verify(spots, times(3)).save(saved.capture());
        assertEquals(List.of("A01", "A03", "A04"), saved.getAllValues().stream().map(Spot::getNumber).toList());
    }

    @Test
    void oneBusySpotKeepsTheWholeZone() {
        Spot busy = withId(new Spot(2L, "A02", SpotCategory.STANDARD, 0), 8);
        busy.applyStatus(SpotStatus.RESERVEE);
        when(spots.findActiveByZones(List.of(2L), null, null)).thenReturn(List.of(spot, busy));
        assertEquals("SPOT_IN_USE", code(() -> service.deactivateAllInZone(2)));
        assertTrue(spot.isActive());
        busy.applyStatus(SpotStatus.LIBRE);
        service.deactivateAllInZone(2);
        assertFalse(spot.isActive() || busy.isActive());
    }

    @Test
    void onlyTheManagerOfTheParkingChangesSpots() {
        user.is(RoleName.MANAGER, 6L);
        assertEquals("FORBIDDEN", code(() -> service.create(2, "B02", SpotCategory.PMR, 5)));
        user.is(RoleName.AGENT, 5L);
        assertEquals("FORBIDDEN", code(() -> service.deactivate(7)));
        assertEquals("NOT_FOUND", code(() -> service.generate(3, "a", 3, SpotCategory.STANDARD)));
    }
}
