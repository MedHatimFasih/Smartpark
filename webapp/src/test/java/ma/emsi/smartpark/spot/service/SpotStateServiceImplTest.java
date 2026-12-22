package ma.emsi.smartpark.spot.service;

import static ma.emsi.smartpark.TestUser.code;
import static ma.emsi.smartpark.TestUser.withId;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import jakarta.enterprise.event.Event;
import java.util.Optional;
import ma.emsi.smartpark.TestUser;
import ma.emsi.smartpark.common.enums.SpotCategory;
import ma.emsi.smartpark.common.enums.SpotStatus;
import ma.emsi.smartpark.common.enums.StatusSource;
import ma.emsi.smartpark.contract.ParkingStructureService;
import ma.emsi.smartpark.contract.event.SpotStatusChanged;
import ma.emsi.smartpark.spot.model.Spot;
import ma.emsi.smartpark.spot.model.SpotStatusHistory;
import ma.emsi.smartpark.spot.repository.SpotRepository;
import ma.emsi.smartpark.spot.repository.SpotStatusHistoryRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** Changement d'état : historique et événement seulement si la transition est permise. */
@ExtendWith(MockitoExtension.class)
class SpotStateServiceImplTest {

    @Mock
    private SpotRepository spots;
    @Mock
    private SpotStatusHistoryRepository history;
    @Mock
    private ParkingStructureService structure;
    @Mock
    private Event<SpotStatusChanged> events;

    @InjectMocks
    private SpotStateServiceImpl service;

    private final Spot spot = withId(new Spot(2L, "A01", SpotCategory.STANDARD, 10), 7);

    @BeforeEach
    void prepare() {
        new TestUser().connectTo(service);
        lenient().when(spots.findByIdForUpdate(7)).thenReturn(Optional.of(spot));
    }

    @Test
    void allowedChangeIsRecordedAndPublished() {
        when(structure.parkingIdOfZone(2)).thenReturn(Optional.of(5L));
        service.changeStatus(7, SpotStatus.RESERVEE, StatusSource.AGENT, "Entrée");
        assertEquals(SpotStatus.RESERVEE, spot.getStatus());
        verify(history).add(any(SpotStatusHistory.class));
        ArgumentCaptor<SpotStatusChanged> event = ArgumentCaptor.forClass(SpotStatusChanged.class);
        verify(events).fire(event.capture());
        assertEquals(5, event.getValue().parkingId());
        assertEquals(SpotStatus.LIBRE, event.getValue().oldStatus());
    }

    @Test
    void forbiddenChangeLeavesTheSpotAsItWas() {
        assertEquals("INVALID_TRANSITION", code(() -> service.changeStatus(7, SpotStatus.OCCUPEE, StatusSource.AGENT, null)));
        assertEquals("VALIDATION_ERROR", code(() -> service.changeStatus(7, null, StatusSource.AGENT, null)));
        assertEquals("VALIDATION_ERROR", code(() -> service.changeStatus(7, SpotStatus.RESERVEE, StatusSource.AGENT, "x".repeat(256))));
        assertEquals("NOT_FOUND", code(() -> service.changeStatus(99, SpotStatus.RESERVEE, StatusSource.AGENT, null)));
        spot.markDeleted();
        assertEquals("SPOT_INACTIVE", code(() -> service.changeStatus(7, SpotStatus.RESERVEE, StatusSource.AGENT, null)));
        assertEquals(SpotStatus.LIBRE, spot.getStatus());
        verifyNoInteractions(history, events);
    }
}
