package ma.emsi.smartpark.auth.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;
import ma.emsi.smartpark.auth.model.Role;
import ma.emsi.smartpark.auth.model.User;
import ma.emsi.smartpark.auth.model.Vehicle;
import ma.emsi.smartpark.auth.repository.UserRepository;
import ma.emsi.smartpark.auth.repository.VehicleRepository;
import ma.emsi.smartpark.common.enums.RoleName;
import ma.emsi.smartpark.common.enums.SpotCategory;
import ma.emsi.smartpark.common.error.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ProfileServiceTest {

    @Mock
    private UserRepository users;

    @Mock
    private VehicleRepository vehicles;

    @Mock
    private Role role;

    @InjectMocks
    private ProfileService service;

    private User user;

    @BeforeEach
    void prepare() {
        user = new User(role, "sara@exemple.test", "hash", "Sara");
        lenient().when(role.getName()).thenReturn(RoleName.DRIVER);
        lenient().when(users.findById(1)).thenReturn(Optional.of(user));
    }

    @Test
    void modifieLeNomEtLeTelephone() {
        service.update(1, " Sara Test ", " +212 600-000000 ");
        assertEquals("Sara Test", user.getFullName());
        assertEquals("+212 600-000000", user.getPhone());

        service.update(1, "Sara", "  ");
        assertNull(user.getPhone());
    }

    @ParameterizedTest
    @ValueSource(strings = {"123", "abcdefghij", "+212 600 000 000 000 0"})
    void refuseUnTelephoneInvalide(String phone) {
        assertError(400, () -> service.update(1, "Sara", phone));
        assertNull(user.getPhone());
    }

    @ParameterizedTest
    @CsvSource({"12345-A-6, 12345-A-6", "' 12345 | a | 6 ', 12345-A-6", "12345 أ 6, 12345-أ-6"})
    void normaliseLaPlaque(String typed, String expected) {
        service.addVehicle(1, typed, SpotCategory.MOTO, " ");

        ArgumentCaptor<Vehicle> saved = ArgumentCaptor.forClass(Vehicle.class);
        verify(vehicles).add(saved.capture());
        assertEquals(expected, saved.getValue().getPlate());
        assertEquals(SpotCategory.MOTO, saved.getValue().getCategory());
        assertNull(saved.getValue().getBrand());
        assertSame(user, saved.getValue().getUser());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "---", "<b>1</b>", "123456789012345678901"})
    void refuseUnePlaqueInvalide(String plate) {
        assertError(400, () -> service.addVehicle(1, plate, SpotCategory.STANDARD, null));
        verify(vehicles, never()).add(any());
    }

    @Test
    void refuseUnVehiculeSiLeCompteNestPasConducteur() {
        when(role.getName()).thenReturn(RoleName.AGENT);
        assertError(403, () -> service.addVehicle(1, "12345-A-6", SpotCategory.STANDARD, null));
        verify(vehicles, never()).add(any());
    }

    @Test
    void refuseDeSupprimerLeVehiculeDunAutre() {
        when(vehicles.findByIdAndUser(9, 1)).thenReturn(Optional.empty());
        assertError(404, () -> service.removeVehicle(1, 9));
        verify(vehicles, never()).remove(any());
    }

    private static void assertError(int status, Runnable action) {
        assertEquals(status, assertThrows(BusinessException.class, action::run).getHttpStatus());
    }
}
