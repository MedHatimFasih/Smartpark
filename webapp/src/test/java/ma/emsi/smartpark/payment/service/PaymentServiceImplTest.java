package ma.emsi.smartpark.payment.service;

import static ma.emsi.smartpark.TestUser.code;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import ma.emsi.smartpark.TestUser;
import ma.emsi.smartpark.common.enums.RoleName;
import ma.emsi.smartpark.payment.model.Payment;
import ma.emsi.smartpark.payment.model.PaymentPurpose;
import ma.emsi.smartpark.payment.repository.BillingLookup;
import ma.emsi.smartpark.payment.repository.PaymentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** Contrat appelé par la réservation (M5) et la sortie (M7). */
@ExtendWith(MockitoExtension.class)
class PaymentServiceImplTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 21, 10, 0);

    @Mock
    private BillingLookup lookup;
    @Mock
    private PaymentRepository payments;
    @Mock
    private PaymentProcessor processor;
    @Mock
    private PaymentAdminService refunds;

    @InjectMocks
    private PaymentServiceImpl service;

    private final TestUser user = new TestUser();

    @BeforeEach
    void connect() {
        user.connectTo(service);
    }

    @Test
    void secondPaymentOfAReservationIsTheExitBalance() {
        user.is(RoleName.AGENT, 1L);
        BillingLookup.ReservationInfo reservation = owner(9);
        service.charge(5, BigDecimal.TEN, "4242");
        verify(processor).chargeReservation(reservation, PaymentPurpose.RESERVATION, BigDecimal.TEN, "4242");

        Payment paid = Payment.charge(5L, null, PaymentPurpose.RESERVATION, BigDecimal.TEN, 1, "4242", NOW);
        paid.succeed("SIM-1", NOW);
        when(payments.findCharges(5, PaymentPurpose.RESERVATION)).thenReturn(List.of(paid));
        service.charge(5, BigDecimal.ONE, "4242");
        verify(processor).chargeReservation(reservation, PaymentPurpose.EXIT, BigDecimal.ONE, "4242");

        service.chargeNoShow(5, BigDecimal.ONE, "4242");
        verify(processor).chargeReservation(reservation, PaymentPurpose.NO_SHOW, BigDecimal.ONE, "4242");
    }

    @Test
    void otherDriversAndOtherParkingsAreRefused() {
        owner(9);
        user.is(RoleName.DRIVER);
        assertEquals("FORBIDDEN", code(() -> service.charge(5, BigDecimal.TEN, "4242")));
        assertEquals("FORBIDDEN", code(() -> service.refundCancelled(5)));
        user.is(RoleName.AGENT, 2L);
        assertEquals("FORBIDDEN", code(() -> service.charge(5, BigDecimal.TEN, "4242")));
        assertEquals("NOT_FOUND", code(() -> service.charge(6, BigDecimal.TEN, "4242")));
        verifyNoInteractions(processor, refunds);
    }

    @Test
    void driverIsRefundedForItsOwnCancellation() {
        user.is(RoleName.DRIVER);
        when(refunds.refundCancelled(owner(TestUser.ID))).thenReturn(BigDecimal.TEN);
        assertEquals(BigDecimal.TEN, service.refundCancelled(5));
        service.charge(5, BigDecimal.TEN, "4242");
        verify(processor).chargeReservation(any(), eq(PaymentPurpose.RESERVATION), any(), anyString());
    }

    private BillingLookup.ReservationInfo owner(long userId) {
        BillingLookup.ReservationInfo reservation = new BillingLookup.ReservationInfo(5, userId, 1, "Parking Centre", "A-01",
                NOW, NOW.plusHours(2), "CONFIRMEE", BigDecimal.TEN);
        when(lookup.reservation(5)).thenReturn(Optional.of(reservation));
        return reservation;
    }
}
