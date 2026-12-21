package ma.emsi.smartpark.payment.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verifyNoInteractions;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;
import ma.emsi.smartpark.common.enums.PaymentStatus;
import ma.emsi.smartpark.common.error.BusinessException;
import ma.emsi.smartpark.common.persistence.IdempotencyKeys;
import ma.emsi.smartpark.common.security.AccessGuard;
import ma.emsi.smartpark.common.validation.RequestValidator;
import ma.emsi.smartpark.payment.model.Payment;
import ma.emsi.smartpark.payment.model.PaymentPurpose;
import ma.emsi.smartpark.payment.repository.PaymentRepository;
import ma.emsi.smartpark.payment.service.dto.PayRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** Double envoi d'un paiement avec la même Idempotency-Key. */
@ExtendWith(MockitoExtension.class)
class DriverBillingServiceTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 21, 10, 0);

    @Mock
    private PaymentRepository payments;
    @Mock
    private PaymentProcessor processor;
    @Mock
    private IdempotencyKeys keys;
    @Mock
    private RequestValidator validator;
    @Mock
    private AccessGuard guard;

    @InjectMocks
    private DriverBillingService service;

    @BeforeEach
    void alreadyUsedKey() {
        Payment failed = spy(Payment.charge(5L, null, PaymentPurpose.RESERVATION, new BigDecimal("30.60"), 1, "0002", NOW));
        lenient().when(failed.getId()).thenReturn(7L);
        failed.fail("SIM-1", "Carte refusée", NOW);
        lenient().when(guard.currentUserId()).thenReturn(9L);
        lenient().when(keys.claim(anyLong(), anyString(), anyString(), any())).thenReturn(false);
        lenient().when(keys.resource(9L, DriverBillingService.OPERATION, "again")).thenReturn(Optional.of(7L));
        lenient().when(payments.findByIdForUpdate(eq(7L))).thenReturn(Optional.of(failed));
    }

    @Test
    void sameKeyReturnsTheFirstResultWithoutANewAttempt() {
        assertEquals(PaymentStatus.FAILED, service.pay(request(5L), " again ").status());
        verifyNoInteractions(processor);
    }

    @Test
    void sameKeyForAnotherReservationIsRefused() {
        assertEquals("DUPLICATE_REQUEST", assertThrows(BusinessException.class, () -> service.pay(request(6L), "again")).getCode());
        verifyNoInteractions(processor);
    }

    @Test
    void keyIsMandatory() {
        assertEquals(400, assertThrows(BusinessException.class, () -> service.pay(request(5L), null)).getHttpStatus());
    }

    private static PayRequest request(long reservationId) {
        return new PayRequest(reservationId, "4242 4242 4242 4242", "Test", "12/30");
    }
}
