package ma.emsi.smartpark.payment.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import ma.emsi.smartpark.common.error.BusinessException;
import ma.emsi.smartpark.payment.model.Payment;
import ma.emsi.smartpark.payment.model.PaymentPurpose;
import ma.emsi.smartpark.payment.repository.BillingLookup;
import ma.emsi.smartpark.payment.repository.BillingLookup.ReservationInfo;
import ma.emsi.smartpark.payment.repository.InvoiceRepository;
import ma.emsi.smartpark.payment.repository.PaymentRepository;
import ma.emsi.smartpark.payment.service.dto.PayRequest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** Paiements en double, limite de trois tentatives et numéro de carte jamais affiché. */
@ExtendWith(MockitoExtension.class)
class PaymentProcessorTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 21, 10, 0);
    private static final ReservationInfo RESERVATION = new ReservationInfo(5L, 9L, 1L, "Parking Centre", "A-01",
            NOW, NOW.plusHours(2), "CONFIRMEE", new BigDecimal("30.60"));

    @Mock
    private PaymentRepository payments;
    @Mock
    private BillingLookup lookup;
    @Mock
    private InvoiceRepository invoices;
    @Mock
    private PaymentGateway gateway;
    @Mock
    private DriverNotifier notifier;

    @InjectMocks
    private PaymentProcessor processor;

    @Test
    void secondPaymentIsRefusedAfterLockingTheReservation() {
        Payment paid = attempt(1);
        paid.succeed("SIM-1", NOW);
        assertEquals("ALREADY_PAID", codeWith(List.of(paid)));
        InOrder order = inOrder(lookup, payments);
        order.verify(lookup).lockReservation(5L);
        order.verify(payments).findChargesForUpdate(5L, PaymentPurpose.RESERVATION);
    }

    @Test
    void cancelledMeanwhileIsNotCharged() {
        when(lookup.lockReservation(5L)).thenReturn("ANNULEE");
        assertEquals("RESERVATION_NOT_PAYABLE", assertThrows(BusinessException.class, () -> processor.chargeReservation(
                RESERVATION, PaymentPurpose.RESERVATION, new BigDecimal("30.60"), "4242424242424242")).getCode());
        verify(gateway, never()).authorize(any(), any());
    }

    @Test
    void fourthAttemptIsRefused() {
        List<Payment> failed = List.of(attempt(1), attempt(2), attempt(3));
        failed.forEach(p -> p.fail("SIM-" + p.getAttempt(), "Refus", NOW));
        assertEquals("MAX_ATTEMPTS", codeWith(failed));
    }

    @Test
    void cardNumberNeverAppearsInToString() {
        String text = new PayRequest(5L, "4242 4242 4242 4242", "Test", "12/30").toString();
        assertFalse(text.contains("4242"));
    }

    private String codeWith(List<Payment> previous) {
        when(payments.findChargesForUpdate(5L, PaymentPurpose.RESERVATION)).thenReturn(previous);
        BusinessException e = assertThrows(BusinessException.class, () -> processor.chargeReservation(RESERVATION,
                PaymentPurpose.RESERVATION, new BigDecimal("30.60"), "4242424242424242"));
        verify(gateway, never()).authorize(any(), any());
        return e.getCode();
    }

    private static Payment attempt(int number) {
        return Payment.charge(5L, null, PaymentPurpose.RESERVATION, new BigDecimal("30.60"), number, "4242", NOW);
    }
}
