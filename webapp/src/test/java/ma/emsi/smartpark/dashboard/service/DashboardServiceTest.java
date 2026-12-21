package ma.emsi.smartpark.dashboard.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import ma.emsi.smartpark.common.enums.ReservationStatus;
import ma.emsi.smartpark.common.enums.RoleName;
import ma.emsi.smartpark.common.error.BusinessException;
import ma.emsi.smartpark.common.security.AccessGuard;
import ma.emsi.smartpark.contract.ParkingStructureService;
import ma.emsi.smartpark.contract.dto.OccupancySnapshot;
import ma.emsi.smartpark.contract.dto.ParkingSummary;
import ma.emsi.smartpark.dashboard.model.DashboardStats;
import ma.emsi.smartpark.dashboard.model.DashboardStats.HourAmount;
import ma.emsi.smartpark.dashboard.model.DashboardStats.HourCount;
import ma.emsi.smartpark.dashboard.model.DashboardStats.StatusCount;
import ma.emsi.smartpark.dashboard.model.DashboardStats.Stay;
import ma.emsi.smartpark.dashboard.model.Overview;
import ma.emsi.smartpark.dashboard.model.Revenue;
import ma.emsi.smartpark.dashboard.repository.DashboardRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class DashboardServiceTest {

    /** 21/06/2026 : le Maroc était à UTC+1. Il est à UTC depuis le 20/09/2026, ce que les anciens JDK ignorent. */
    private Instant now = Instant.parse("2026-06-21T10:00:00Z");

    @Mock private DashboardRepository repository;
    @Mock private ParkingStructureService structure;
    @Mock private AccessGuard guard;
    @InjectMocks private DashboardService service;

    @BeforeEach
    void setUp() {
        service.clock = () -> now;
        lenient().when(structure.allParkings()).thenReturn(List.of(parking(1, "Centre"), parking(2, "Gare")));
        lenient().when(structure.occupancy(1)).thenReturn(Optional.of(new OccupancySnapshot(1, 10, 6, 1, 2, 1)));
        lenient().when(structure.occupancy(2)).thenReturn(Optional.of(new OccupancySnapshot(2, 20, 20, 0, 0, 0)));
        lenient().when(guard.canAccessParking(anyLong())).thenReturn(true);
        lenient().when(repository.load(any(), any())).thenReturn(new DashboardStats(
                List.of(amount(1L, "2026-06-21T08:00", "30.00"), amount(1L, "2026-06-21T09:00", "-10.00"),
                        // 23 h UTC le 20 : déjà le 21 au Maroc
                        amount(1L, "2026-06-20T23:00", "5.00"), amount(2L, "2026-06-02T10:00", "100.00"),
                        // 23 h UTC le 31 mai : déjà juin au Maroc
                        amount(2L, "2026-05-31T23:00", "7.00"), amount(2L, "2026-05-31T22:00", "40.00"),
                        amount(null, "2026-06-05T10:00", "200.00")),
                List.of(new StatusCount(1, "TERMINEE", 3), new StatusCount(2, "TERMINEE", 1), new StatusCount(2, "ANNULEE", 2)),
                List.of(new Stay(1, 3, 3 * 3600), new Stay(2, 1, 2 * 3600)),
                List.of(new HourCount(1, LocalDateTime.parse("2026-06-20T23:00"), 2), new HourCount(2, LocalDateTime.parse("2026-06-19T08:00"), 4)),
                List.of(new StatusCount(1, "OPEN", 2), new StatusCount(1, "IN_PROGRESS", 1), new StatusCount(2, "CLOSED", 5))));
    }

    private static ParkingSummary parking(long id, String name) {
        return new ParkingSummary(id, name, "", 0, 0, 0);
    }

    private static HourAmount amount(Long parking, String hour, String amount) {
        return new HourAmount(parking, LocalDateTime.parse(hour), new BigDecimal(amount));
    }

    @Test
    void administrateurVoitTout() {
        when(guard.isAdmin()).thenReturn(true);
        Overview o = service.overview(null);
        assertEquals(new Overview.Occupancy(30, 26, 1, 2, 1, new BigDecimal("10.0")), o.occupancy());
        assertEquals(new BigDecimal("25.00"), o.revenueToday());
        assertEquals(new BigDecimal("132.00"), o.revenueMonth());
        assertEquals(new BigDecimal("200.00"), o.subscriptionsMonth());
        assertEquals(4, o.reservations().get(ReservationStatus.TERMINEE));
        assertEquals(0, o.reservations().get(ReservationStatus.CONFIRMEE));
        assertEquals(75, o.averageStayMinutes(), "moyenne pondérée : 5 h pour 4 stationnements");
        assertEquals(new Overview.Incidents(2, 1, 5), o.incidents());
        assertEquals(new BigDecimal("30.0"), o.parkings().get(0).occupancy().ratePercent());
        assertEquals(3, o.parkings().get(0).openIncidents());
    }

    @Test
    void gestionnaireVoitSeulementSesParkings() {
        when(guard.canAccessParking(2)).thenReturn(false);
        Overview o = service.overview(null);
        assertEquals(List.of("Centre"), o.parkings().stream().map(Overview.ParkingRow::name).toList());
        assertEquals(10, o.occupancy().capacity());
        assertEquals(new BigDecimal("25.00"), o.revenueMonth());
        assertNull(o.subscriptionsMonth());
        assertEquals(0, o.incidents().closed());
        assertEquals(2, service.peakHours(null).stream().mapToLong(h -> h.entries()).sum());
    }

    @Test
    void autreRoleOuParkingDUnAutreRefuse() {
        when(guard.requireRole(RoleName.ADMIN, RoleName.MANAGER)).thenThrow(AccessGuard.forbidden()).thenReturn(RoleName.MANAGER);
        assertEquals(403, assertThrows(BusinessException.class, () -> service.overview(null)).getHttpStatus());
        doThrow(AccessGuard.forbidden()).when(guard).requireParkingAccess(2);
        assertEquals(403, assertThrows(BusinessException.class, () -> service.revenue(2L)).getHttpStatus());
        verify(repository, never()).load(any(), any());
    }

    @Test
    void parkingInconnu() {
        assertEquals(404, assertThrows(BusinessException.class, () -> service.overview(99L)).getHttpStatus());
    }

    @Test
    void revenusRangesParJourEtMoisDuMaroc() {
        Revenue r = service.revenue(null);
        assertEquals(30, r.daily().size());
        assertEquals(new Revenue.Point(LocalDate.of(2026, 6, 21), new BigDecimal("25.00")), r.daily().get(29));
        assertEquals(new Revenue.Point(LocalDate.of(2026, 6, 20), new BigDecimal("0.00")), r.daily().get(28));
        assertEquals(12, r.monthly().size());
        assertEquals(LocalDate.of(2025, 7, 1), r.monthly().get(0).date());
        assertEquals(new BigDecimal("40.00"), r.monthly().get(10).amount());
        assertEquals(new BigDecimal("132.00"), r.monthly().get(11).amount());
        assertEquals(new BigDecimal("107.00"), service.revenue(2L).monthly().get(11).amount());
    }

    @Test
    void heuresDePointeSurVingtQuatreHeures() {
        var hours = service.peakHours(null);
        assertEquals(24, hours.size());
        assertEquals(2, hours.get(0).entries());
        assertEquals(4, hours.get(9).entries());
    }

    @Test
    void cacheDe60SecondesMaisOccupationEnDirect() {
        service.overview(null);
        now = now.plusSeconds(59);
        when(structure.occupancy(1)).thenReturn(Optional.of(new OccupancySnapshot(1, 10, 0, 0, 10, 0)));
        assertEquals(10, service.overview(null).occupancy().occupied());
        service.revenue(1L);
        verify(repository, times(1)).load(any(), any());
        now = now.plusSeconds(1);
        service.overview(null);
        verify(repository, times(2)).load(any(), any());
    }

    @Test
    void exportCsv() {
        when(structure.allParkings()).thenReturn(List.of(parking(1, "=1+1;\"A\""), parking(2, "Gare")));
        String csv = service.csv(null);
        assertTrue(csv.startsWith("\uFEFFParking;Capacité;"));
        assertTrue(csv.contains("\r\n\"'=1+1;\"\"A\"\"\";10;6;1;2;1;30,0;25,00;3;60;3\r\n"), csv);
        assertTrue(csv.contains("\r\n2026-06-21;25,00\r\n"));
        assertTrue(csv.contains("\r\n2026-06;132,00\r\n"));
        assertTrue(csv.contains("\r\nTERMINEE;4\r\n"));
        assertTrue(csv.endsWith("\r\n23 h;0\r\n"));
    }

    @Test
    void aucunParking() {
        when(structure.allParkings()).thenReturn(List.of());
        Overview o = service.overview(null);
        assertEquals(new BigDecimal("0.0"), o.occupancy().ratePercent());
        assertNull(o.averageStayMinutes());
    }
}
