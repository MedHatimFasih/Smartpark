package ma.emsi.smartpark.notification.driver.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import jakarta.enterprise.inject.Instance;
import java.util.List;
import java.util.Optional;
import ma.emsi.smartpark.common.enums.NotificationType;
import ma.emsi.smartpark.common.enums.RoleName;
import ma.emsi.smartpark.common.error.BusinessException;
import ma.emsi.smartpark.contract.NotificationService;
import ma.emsi.smartpark.contract.ParkingQueryService;
import ma.emsi.smartpark.contract.UserContext;
import ma.emsi.smartpark.contract.dto.ParkingSummary;
import ma.emsi.smartpark.notification.driver.repository.FavoriteParkingRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class FavoriteParkingServiceTest {

    @Mock
    private FavoriteParkingRepository favorites;

    @Mock
    private UserContext userContext;

    @Mock
    private NotificationService sender;

    @Mock
    private Instance<ParkingQueryService> parkings;

    @Mock
    private ParkingQueryService parkingQuery;

    @InjectMocks
    private FavoriteParkingService service;

    @BeforeEach
    void prepare() {
        lenient().when(userContext.currentRole()).thenReturn(RoleName.DRIVER);
        lenient().when(userContext.currentUserId()).thenReturn(3L);
        lenient().when(parkings.isResolvable()).thenReturn(true);
        lenient().when(parkings.get()).thenReturn(parkingQuery);
    }

    private static ParkingSummary parking(int free) {
        return new ParkingSummary(1, "Centre", "Rue A", 33.5, -7.6, free);
    }

    @Test
    void parkingCompletEstRetenu() {
        when(favorites.allParkingIds()).thenReturn(List.of(1L));
        when(parkingQuery.findById(1)).thenReturn(Optional.of(parking(0)));
        assertEquals(0, service.checkAvailability());
        verify(favorites).markFull(1);
        verify(favorites, never()).releaseFull(anyLong());
    }

    @Test
    void placeLibereeApresCompletPrevientLesConducteurs() {
        when(favorites.allParkingIds()).thenReturn(List.of(1L));
        when(parkingQuery.findById(1)).thenReturn(Optional.of(parking(2)));
        when(favorites.releaseFull(1)).thenReturn(List.of(3L, 5L));
        assertEquals(2, service.checkAvailability());
        verify(sender).notifyUser(eq(3L), eq(NotificationType.FAVORITE_AVAILABLE), anyString(), anyString());
        verify(sender).notifyUser(eq(5L), eq(NotificationType.FAVORITE_AVAILABLE), anyString(), anyString());
    }

    @Test
    void sansM2RienNEstFait() {
        when(parkings.isResolvable()).thenReturn(false);
        assertEquals(0, service.checkAvailability());
        verifyNoInteractions(favorites, sender);
    }

    @Test
    void ajoutLimiteADixEtParkingInconnu() {
        when(favorites.parkingIds(3)).thenReturn(List.of());
        when(favorites.count(3)).thenReturn(10L);
        assertEquals(409, assertThrows(BusinessException.class, () -> service.add(1)).getHttpStatus());

        when(favorites.count(3)).thenReturn(0L);
        when(favorites.add(eq(3L), eq(999L), any())).thenReturn(false);
        assertEquals(404, assertThrows(BusinessException.class, () -> service.add(999)).getHttpStatus());
    }

    @Test
    void reserveAuxConducteurs() {
        when(userContext.currentRole()).thenReturn(RoleName.MANAGER);
        assertEquals(403, assertThrows(BusinessException.class, () -> service.add(1)).getHttpStatus());
        assertEquals(403, assertThrows(BusinessException.class, service::list).getHttpStatus());
    }

    @Test
    void retirerUnParkingAbsent404() {
        when(favorites.remove(3, 1)).thenReturn(false);
        assertEquals(404, assertThrows(BusinessException.class, () -> service.remove(1)).getHttpStatus());
    }
}
