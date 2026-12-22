package ma.emsi.smartpark.parking.service;

import static ma.emsi.smartpark.TestUser.code;
import static ma.emsi.smartpark.TestUser.withId;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import ma.emsi.smartpark.TestUser;
import ma.emsi.smartpark.common.enums.RoleName;
import ma.emsi.smartpark.common.enums.SpotCategory;
import ma.emsi.smartpark.common.enums.SpotStatus;
import ma.emsi.smartpark.common.validation.RequestValidator;
import ma.emsi.smartpark.contract.ReservationQueryService;
import ma.emsi.smartpark.contract.SpotQueryService;
import ma.emsi.smartpark.contract.dto.OccupancySnapshot;
import ma.emsi.smartpark.contract.dto.ParkingSummary;
import ma.emsi.smartpark.contract.dto.ReservationSummary;
import ma.emsi.smartpark.contract.dto.SpotSummary;
import ma.emsi.smartpark.parking.model.Parking;
import ma.emsi.smartpark.parking.model.ParkingZone;
import ma.emsi.smartpark.parking.repository.ParkingRepository;
import ma.emsi.smartpark.parking.repository.ParkingZoneRepository;
import ma.emsi.smartpark.parking.service.dto.ParkingRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** Parkings : qui voit quoi, ouverture, suppression et recherche autour d'un point. */
@ExtendWith(MockitoExtension.class)
class ParkingServiceTest {

    @Mock
    private ParkingRepository parkings;
    @Mock
    private ParkingZoneRepository zones;
    @Mock
    private RequestValidator validator;
    @Mock
    private SpotQueryService spots;
    @Mock
    private ReservationQueryService reservations;

    @InjectMocks
    private ParkingService service;

    private final TestUser user = new TestUser();

    @BeforeEach
    void connect() {
        user.connectTo(service);
    }

    @Test
    void closedParkingIsHiddenFromDriversAndOtherManagers() {
        Parking closed = stored(5, "33.57", false);
        assertSame(closed, service.get(5));
        user.is(RoleName.MANAGER, 5L);
        assertSame(closed, service.get(5));
        user.is(RoleName.MANAGER, 6L);
        assertEquals("NOT_FOUND", code(() -> service.get(5)));
        user.is(RoleName.DRIVER);
        assertEquals("NOT_FOUND", code(() -> service.get(5)));
        closed.setActive(true);
        assertSame(closed, service.get(5));
    }

    @Test
    void listDependsOnTheRole() {
        service.list("x", ParkingService.StatusFilter.INACTIVE, 0, 20);
        verify(parkings).search("x", false, null, 0, 20);
        user.is(RoleName.MANAGER, 5L);
        service.list(null, ParkingService.StatusFilter.ALL, 0, 20);
        verify(parkings).search(null, null, Set.of(5L), 0, 20);
        user.is(RoleName.DRIVER);
        service.count(null, ParkingService.StatusFilter.INACTIVE);
        verify(parkings).count(null, true, null); // un conducteur ne voit que les parkings ouverts
    }

    @Test
    void newParkingStaysClosedAndHasAFirstZone() {
        when(parkings.save(any())).thenAnswer(call -> call.getArgument(0));
        Parking parking = service.create(request(null));
        assertFalse(parking.isActive());
        assertEquals("Centre", parking.getName());
        assertEquals("{\"MON\":[\"08:00\",\"20:00\"]}", parking.getOpeningHours());
        verify(zones).save(any(ParkingZone.class));

        user.is(RoleName.MANAGER, 5L);
        assertEquals("FORBIDDEN", code(() -> service.create(request(null))));
    }

    @Test
    void updateRefusesOldDataAndOtherManagers() {
        Parking parking = stored(5, "33.57", true);
        user.is(RoleName.MANAGER, 5L);
        assertEquals("STALE_DATA", code(() -> service.update(5, request(9))));
        service.update(5, request(0));
        assertEquals("Centre", parking.getName());
        user.is(RoleName.MANAGER, 6L);
        assertEquals("FORBIDDEN", code(() -> service.update(5, request(0))));
        user.is(RoleName.AGENT, 5L);
        assertEquals("FORBIDDEN", code(() -> service.update(5, request(0))));
    }

    @Test
    void parkingWithoutSpotCannotOpen() {
        Parking parking = locked(5);
        parking.setActive(false);
        assertEquals("PARKING_EMPTY", code(() -> service.setActive(5, true)));
        occupancy(5, 10, 10, 0, 0);
        assertTrue(service.setActive(5, true).isActive());
        assertFalse(service.setActive(5, false).isActive());
    }

    @Test
    void parkingInUseCannotBeDeleted() {
        Parking parking = locked(5);
        occupancy(5, 10, 9, 0, 1);
        assertEquals("PARKING_IN_USE", code(() -> service.delete(5)));

        occupancy(5, 10, 10, 0, 0);
        when(spots.findByParking(5, null)).thenReturn(List.of(new SpotSummary(7, 5, 2, "A01", SpotCategory.STANDARD, SpotStatus.LIBRE, 0, true)));
        when(reservations.findActiveBySpot(7)).thenReturn(Optional.of(mock(ReservationSummary.class)), Optional.empty());
        assertEquals("PARKING_RESERVED", code(() -> service.delete(5)));
        assertFalse(parking.isDeleted());

        service.delete(5);
        assertTrue(parking.isDeleted());
    }

    @Test
    void nearbyIsSortedByDistanceWithinTheRadius() {
        Parking far = stored(1, "33.5800", true);
        Parking near = stored(2, "33.5710", true);
        Parking corner = stored(3, "33.6100", true); // dans le carré de recherche, hors du cercle
        when(parkings.findActiveInBox(any(), any(), any(), any())).thenReturn(List.of(far, near, corner));
        occupancy(1, 10, 4, 0, 6);
        occupancy(2, 10, 3, 0, 7);
        assertEquals(List.of(2L, 1L), service.nearby(33.5700, -7.5900, 2000, null).stream().map(ParkingSummary::id).toList());

        when(spots.countFree(2, SpotCategory.PMR)).thenReturn(0);
        when(spots.countFree(1, SpotCategory.PMR)).thenReturn(1);
        assertEquals(List.of(1L), service.nearby(33.5700, -7.5900, 2000, SpotCategory.PMR).stream().map(ParkingSummary::id).toList());
    }

    @ParameterizedTest
    @CsvSource({"91, 0, 100", "0, -181, 100", "0, 0, 0", "0, 0, 50001"})
    void nearbyRefusesImpossibleValues(double latitude, double longitude, int radius) {
        assertEquals("VALIDATION_ERROR", code(() -> service.nearby(latitude, longitude, radius, null)));
    }

    @Test
    void distanceBetweenCasablancaAndRabat() {
        assertEquals(85_000, GeoDistance.meters(33.5731, -7.5898, 34.0209, -6.8416), 1_500);
    }

    private Parking stored(long id, String latitude, boolean active) {
        Parking parking = withId(new Parking("P" + id, "Rue " + id, new BigDecimal(latitude), new BigDecimal("-7.5900"), null, 1L), id);
        parking.setActive(active);
        lenient().when(parkings.findById(id)).thenReturn(Optional.of(parking));
        return parking;
    }

    private Parking locked(long id) {
        Parking parking = stored(id, "33.57", true);
        when(parkings.findByIdForUpdate(id)).thenReturn(Optional.of(parking));
        return parking;
    }

    private void occupancy(long id, int capacity, int free, int reserved, int occupied) {
        when(parkings.occupancy(id)).thenReturn(Optional.of(new OccupancySnapshot(id, capacity, free, reserved, occupied, 0)));
    }

    private static ParkingRequest request(Integer version) {
        return new ParkingRequest(" Centre ", "Rue 1", new BigDecimal("33.57"), new BigDecimal("-7.59"),
                Map.of("MON", List.of("08:00", "20:00")), version);
    }
}
