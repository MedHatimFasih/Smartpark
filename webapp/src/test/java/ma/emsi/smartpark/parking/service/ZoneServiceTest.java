package ma.emsi.smartpark.parking.service;

import static ma.emsi.smartpark.TestUser.code;
import static ma.emsi.smartpark.TestUser.withId;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import ma.emsi.smartpark.common.security.AccessGuard;
import ma.emsi.smartpark.common.validation.RequestValidator;
import ma.emsi.smartpark.contract.SpotCommandService;
import ma.emsi.smartpark.parking.model.Parking;
import ma.emsi.smartpark.parking.model.ParkingZone;
import ma.emsi.smartpark.parking.repository.ParkingRepository;
import ma.emsi.smartpark.parking.repository.ParkingZoneRepository;
import ma.emsi.smartpark.parking.service.dto.ZoneRequest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** Zones : code unique, dernière zone gardée, places désactivées avec la zone. */
@ExtendWith(MockitoExtension.class)
class ZoneServiceTest {

    @Mock
    private ParkingRepository parkings;
    @Mock
    private ParkingZoneRepository zones;
    @Mock
    private ParkingService parkingService;
    @Mock
    private RequestValidator validator;
    @Mock
    private SpotCommandService spotCommands;

    @InjectMocks
    private ZoneService service;

    private final Parking parking = withId(new Parking("P", "Rue", BigDecimal.ONE, BigDecimal.ONE, null, 1L), 5);
    private final ParkingZone zone = withId(new ParkingZone(parking, "A", "Zone A", 0), 2);

    @Test
    void createsAZoneWithAUniqueCode() {
        when(parkings.findById(5)).thenReturn(Optional.of(parking));
        when(zones.save(any())).thenAnswer(call -> call.getArgument(0));
        assertEquals("B1", service.create(5, new ZoneRequest(" b1 ", "Zone B", -1, null)).getCode());
        when(zones.codeExists(5, "B1", null)).thenReturn(true);
        assertEquals("ZONE_CODE_TAKEN", code(() -> service.create(5, new ZoneRequest("b1", "Zone B", -1, null))));
    }

    @Test
    void updateChecksTheVersionAndTheCode() {
        when(zones.findById(2)).thenReturn(Optional.of(zone));
        assertEquals("STALE_DATA", code(() -> service.update(2, new ZoneRequest("C", "Zone C", 1, 4))));
        when(zones.codeExists(5, "C", 2L)).thenReturn(true, false);
        assertEquals("ZONE_CODE_TAKEN", code(() -> service.update(2, new ZoneRequest("c", "Zone C", 1, 0))));
        assertEquals("C", service.update(2, new ZoneRequest("c", "Zone C", 1, 0)).getCode());
        assertSame(zone, service.get(2));
    }

    @Test
    void lastZoneIsKept() {
        when(zones.findById(2)).thenReturn(Optional.of(zone));
        when(zones.findActiveByParking(5)).thenReturn(List.of(zone));
        assertEquals("LAST_ZONE", code(() -> service.delete(2)));
        verify(spotCommands, never()).deactivateAllInZone(anyLong());

        when(zones.findActiveByParking(5)).thenReturn(List.of(zone, zone));
        service.delete(2);
        verify(spotCommands).deactivateAllInZone(2);
        assertFalse(zone.isActive());
    }

    @Test
    void refusedAccessChangesNothing() {
        when(zones.findById(2)).thenReturn(Optional.of(zone));
        org.mockito.Mockito.doThrow(AccessGuard.forbidden()).when(parkingService).requireEditor(5);
        assertEquals("FORBIDDEN", code(() -> service.delete(2)));
        assertEquals("FORBIDDEN", code(() -> service.create(5, new ZoneRequest("B", "Zone B", 0, null))));
        assertTrue(zone.isActive());
    }
}
