package ma.emsi.smartpark.payment.service;

import static ma.emsi.smartpark.TestUser.code;
import static ma.emsi.smartpark.TestUser.withId;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import ma.emsi.smartpark.TestUser;
import ma.emsi.smartpark.common.enums.NotificationType;
import ma.emsi.smartpark.common.enums.PaymentStatus;
import ma.emsi.smartpark.contract.dto.PaymentResult;
import ma.emsi.smartpark.payment.model.Invoice;
import ma.emsi.smartpark.payment.model.Payment;
import ma.emsi.smartpark.payment.model.PaymentPurpose;
import ma.emsi.smartpark.payment.model.Subscription;
import ma.emsi.smartpark.payment.repository.BillingLookup;
import ma.emsi.smartpark.payment.repository.InvoiceRepository;
import ma.emsi.smartpark.payment.repository.PaymentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

/** Résultat d'un débit : facture et notification si accepté, tentatives restantes si refusé. */
@ExtendWith(MockitoExtension.class)
class PaymentChargeTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 21, 10, 0);
    private static final BillingLookup.ReservationInfo RESERVATION = new BillingLookup.ReservationInfo(5, 9, 1, "Parking Centre", "A-01",
            NOW, NOW.plusHours(2), "CONFIRMEE", new BigDecimal("30.60"));
    private static final String GOOD_CARD = "4242424242424242";
    private static final String REFUSED_CARD = "4000000000000000";

    @Mock
    private PaymentRepository payments;
    @Mock
    private BillingLookup lookup;
    @Mock
    private InvoiceRepository invoices;
    @Spy
    private SimulatedPaymentGateway gateway;
    @Mock
    private DriverNotifier notifier;

    @InjectMocks
    private PaymentProcessor processor;

    @BeforeEach
    void connect() {
        new TestUser().connectTo(processor);
        lenient().when(payments.save(any())).thenAnswer(call -> withId(call.<Payment>getArgument(0), 7));
    }

    @Test
    void acceptedPaymentCreatesTheInvoice() {
        when(invoices.nextNumber(anyInt())).thenReturn("F-2026-0001");
        assertEquals(PaymentStatus.SUCCEEDED, pay(PaymentPurpose.RESERVATION, GOOD_CARD).status());
        assertEquals(new BigDecimal("30.60"), invoice().getParkingAmount());
        verify(notifier).notify(eq(9L), eq(NotificationType.PAYMENT_SUCCEEDED), anyString(), contains("30.60 MAD"));
        verify(payments).audit(eq(TestUser.ID), eq("PAYMENT"), eq(true), contains("réservation n° 5"));
    }

    @Test
    void exitBalanceIsInvoicedAsAPenalty() {
        pay(PaymentPurpose.EXIT, GOOD_CARD);
        assertEquals(new BigDecimal("30.60"), invoice().getPenalty());
        assertEquals(new BigDecimal("30.60"), invoice().getTotal());
    }

    @Test
    void refusedPaymentSaysHowManyAttemptsAreLeft() {
        PaymentResult result = pay(PaymentPurpose.RESERVATION, REFUSED_CARD);
        assertEquals(PaymentStatus.FAILED, result.status());
        verify(notifier).notify(eq(9L), eq(NotificationType.PAYMENT_FAILED), anyString(), contains("Tentatives restantes : 2"));
        verify(payments).audit(any(), eq("PAYMENT"), eq(false), anyString());
        verify(invoices, never()).save(any());
    }

    @Test
    void pendingPaymentBlocksAnotherOne() {
        when(payments.findChargesForUpdate(5, PaymentPurpose.RESERVATION)).thenReturn(List.of(
                Payment.charge(5L, null, PaymentPurpose.RESERVATION, BigDecimal.TEN, 1, "4242", NOW)));
        assertEquals("PAYMENT_IN_PROGRESS", code(() -> pay(PaymentPurpose.RESERVATION, GOOD_CARD)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "100000"})
    void impossibleAmountIsRefused(String amount) {
        assertEquals("VALIDATION_ERROR", code(() -> processor.chargeReservation(RESERVATION, PaymentPurpose.RESERVATION, new BigDecimal(amount), GOOD_CARD)));
        verify(payments, never()).save(any());
    }

    @Test
    void subscriptionPaymentTellsTheDriver() {
        Subscription subscription = withId(new Subscription(9, "Mensuel", NOW.toLocalDate(), NOW.toLocalDate().plusMonths(1), BigDecimal.ONE, NOW), 3);
        assertEquals(PaymentStatus.SUCCEEDED, processor.chargeSubscription(subscription, new BigDecimal("300"), GOOD_CARD).status());
        verify(notifier).notify(eq(9L), eq(NotificationType.PAYMENT_SUCCEEDED), eq("Abonnement activé"), anyString());
        assertEquals(PaymentStatus.FAILED, processor.chargeSubscription(subscription, new BigDecimal("300"), REFUSED_CARD).status());
        assertThrows(IllegalArgumentException.class, () -> pay(PaymentPurpose.SUBSCRIPTION, GOOD_CARD));
    }

    private PaymentResult pay(PaymentPurpose purpose, String card) {
        return processor.chargeReservation(RESERVATION, purpose, new BigDecimal("30.60"), card);
    }

    private Invoice invoice() {
        ArgumentCaptor<Invoice> saved = ArgumentCaptor.forClass(Invoice.class);
        verify(invoices).save(saved.capture());
        return saved.getValue();
    }
}
