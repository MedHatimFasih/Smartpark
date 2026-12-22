package ma.emsi.smartpark.payment.service;

import static ma.emsi.smartpark.TestUser.code;
import static ma.emsi.smartpark.TestUser.withId;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.parser.PdfTextExtractor;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import ma.emsi.smartpark.TestUser;
import ma.emsi.smartpark.common.api.UserRef;
import ma.emsi.smartpark.common.enums.PaymentStatus;
import ma.emsi.smartpark.common.enums.RoleName;
import ma.emsi.smartpark.common.persistence.IdempotencyKeys;
import ma.emsi.smartpark.common.validation.RequestValidator;
import ma.emsi.smartpark.contract.dto.PaymentResult;
import ma.emsi.smartpark.payment.model.Invoice;
import ma.emsi.smartpark.payment.model.Payment;
import ma.emsi.smartpark.payment.model.PaymentPurpose;
import ma.emsi.smartpark.payment.model.Subscription;
import ma.emsi.smartpark.payment.repository.BillingLookup;
import ma.emsi.smartpark.payment.repository.InvoiceRepository;
import ma.emsi.smartpark.payment.repository.PaymentRepository;
import ma.emsi.smartpark.payment.repository.SubscriptionRepository;
import ma.emsi.smartpark.payment.service.dto.PayRequest;
import ma.emsi.smartpark.payment.service.dto.PayableReservation;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** Ce que le conducteur doit payer, et les factures qu'il peut ouvrir. */
@ExtendWith(MockitoExtension.class)
class DriverPaymentTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 21, 10, 0);

    @Mock
    private BillingLookup lookup;
    @Mock
    private PaymentRepository payments;
    @Mock
    private InvoiceRepository invoices;
    @Mock
    private SubscriptionRepository subscriptions;
    @Mock
    private PaymentProcessor processor;
    @Mock
    private IdempotencyKeys keys;
    @Mock
    private RequestValidator validator;

    @InjectMocks
    private DriverBillingService service;

    private final TestUser user = new TestUser();

    @BeforeEach
    void connect() {
        user.connectTo(service);
        user.is(RoleName.DRIVER);
    }

    @Test
    void unpaidReservationIsDueWithItsFailedAttempts() {
        due(reservation(5, TestUser.ID, "CONFIRMEE", "30.00"));
        Payment failed = paid(5, PaymentPurpose.RESERVATION, "30.00");
        failed.fail("SIM-1", "Refus", NOW);
        when(payments.findForTargets(List.of(5L), List.of())).thenReturn(List.of(failed));
        PayableReservation line = service.payable().get(0);
        assertEquals(new BigDecimal("30.00"), line.getAmount());
        assertEquals(1, line.getAttempts());
    }

    /** Prolongée de 8 DH après le paiement, et sortie en retard (5 DH) : 13 DH à la sortie. */
    @Test
    void extensionAndLatePenaltyAreDueAfterTheExit() {
        due(reservation(5, TestUser.ID, "TERMINEE", "38.00"));
        when(lookup.exitPenalty(5)).thenReturn(new BigDecimal("5.00"));
        Payment price = paid(5, PaymentPurpose.RESERVATION, "30.00");
        when(payments.findForTargets(List.of(5L), List.of())).thenReturn(List.of(price), List.of(price, paid(5, PaymentPurpose.EXIT, "13.00")));
        assertEquals(new BigDecimal("13.00"), service.payable().get(0).getAmount());
        assertTrue(service.payable().isEmpty()); // solde réglé
    }

    @Test
    void theServerChoosesTheAmount() {
        known(reservation(5, TestUser.ID, "CONFIRMEE", "30.00"));
        service.pay(request());
        verify(processor).chargeReservation(any(), eq(PaymentPurpose.RESERVATION), eq(new BigDecimal("30.00")), anyString());

        known(reservation(5, TestUser.ID, "TERMINEE", "38.00"));
        when(lookup.exitPenalty(5)).thenReturn(BigDecimal.ZERO);
        when(payments.findCharges(5, PaymentPurpose.RESERVATION)).thenReturn(List.of(paid(5, PaymentPurpose.RESERVATION, "30.00")));
        service.pay(request());
        verify(processor).chargeReservation(any(), eq(PaymentPurpose.EXIT), eq(new BigDecimal("8.00")), anyString());
    }

    @Test
    void newKeyPaysAndRemembersTheResult() {
        known(reservation(5, TestUser.ID, "CONFIRMEE", "30.00"));
        when(keys.claim(eq(TestUser.ID), anyString(), eq("k1"), any())).thenReturn(true);
        when(processor.chargeReservation(any(), any(), any(), anyString())).thenReturn(new PaymentResult(7, PaymentStatus.SUCCEEDED, "ok"));
        assertEquals(7, service.pay(request(), "k1").paymentId());
        verify(keys).setResource(TestUser.ID, DriverBillingService.OPERATION, "k1", 7);
    }

    @Test
    void someoneElsesOrCancelledReservationIsNotPaid() {
        assertEquals("NOT_FOUND", code(() -> service.pay(request())));
        known(reservation(5, 99, "CONFIRMEE", "30.00"));
        assertEquals("FORBIDDEN", code(() -> service.pay(request())));
        known(reservation(5, TestUser.ID, "ANNULEE", "30.00"));
        assertEquals("RESERVATION_NOT_PAYABLE", code(() -> service.pay(request())));
        user.is(RoleName.MANAGER, 1L);
        assertEquals("FORBIDDEN", code(() -> service.pay(request())));
        verifyNoInteractions(processor);
    }

    @Test
    void totalPaidSubtractsRefunds() {
        Payment charge = paid(5, PaymentPurpose.RESERVATION, "30.00");
        Payment refund = Payment.refundOf(charge, new BigDecimal("10.00"), "geste", 2L, "R", NOW);
        Payment failed = paid(5, PaymentPurpose.EXIT, "8.00");
        failed.fail("SIM", "Refus", NOW);
        assertEquals(new BigDecimal("20.00"), DriverBillingService.paidTotal(List.of(charge, refund, failed)));

        when(payments.findForTargets(any(), any())).thenReturn(List.of(charge, refund));
        service.myInvoices();
        verify(invoices).findForPayments(List.of(7L)); // pas de facture pour un remboursement
    }

    @Test
    void invoiceIsReadOnlyByItsDriverAndTheStaffOfTheParking() throws Exception {
        invoice(paid(5, PaymentPurpose.RESERVATION, "30.00"));
        known(reservation(5, TestUser.ID, "CONFIRMEE", "30.00"));
        when(lookup.users(List.of(TestUser.ID))).thenReturn(Map.of(TestUser.ID, new UserRef(TestUser.ID, "Sara", "sara@exemple.test")));
        DriverBillingService.InvoicePdf pdf = service.invoicePdf(4);
        assertEquals("F-2026-0001.pdf", pdf.fileName());
        String text = new PdfTextExtractor(new PdfReader(pdf.content())).getTextFromPage(1);
        assertTrue(text.contains("Sara") && text.contains("30.00 MAD") && text.contains("A-01"), text);

        user.is(RoleName.MANAGER, 1L);
        assertEquals("F-2026-0001.pdf", service.invoicePdf(4).fileName());
        user.is(RoleName.MANAGER, 2L);
        assertEquals("FORBIDDEN", code(() -> service.invoicePdf(4)));
        user.is(RoleName.DRIVER);
        known(reservation(5, 99, "CONFIRMEE", "30.00"));
        assertEquals("FORBIDDEN", code(() -> service.invoicePdf(4)));
    }

    @Test
    void subscriptionInvoiceIsPrivate() {
        invoice(charge(null, 3L, PaymentPurpose.SUBSCRIPTION, "300.00"));
        when(subscriptions.findById(3)).thenReturn(Optional.of(subscription(TestUser.ID)), Optional.of(subscription(99)), Optional.of(subscription(99)));
        assertEquals("F-2026-0001.pdf", service.invoicePdf(4).fileName());
        assertEquals("FORBIDDEN", code(() -> service.invoicePdf(4)));
        user.is(RoleName.ADMIN);
        assertEquals("F-2026-0001.pdf", service.invoicePdf(4).fileName());
    }

    private void due(BillingLookup.ReservationInfo reservation) {
        when(lookup.reservationsToPay(TestUser.ID)).thenReturn(List.of(reservation));
    }

    private void known(BillingLookup.ReservationInfo reservation) {
        when(lookup.reservation(5)).thenReturn(Optional.of(reservation));
    }

    private void invoice(Payment payment) {
        when(invoices.findById(4)).thenReturn(Optional.of(
                new Invoice(payment, "F-2026-0001", payment.getAmount(), BigDecimal.ZERO, BigDecimal.ZERO, NOW)));
    }

    private static Payment paid(long reservationId, PaymentPurpose purpose, String amount) {
        return charge(reservationId, null, purpose, amount);
    }

    private static Payment charge(Long reservationId, Long subscriptionId, PaymentPurpose purpose, String amount) {
        Payment payment = withId(Payment.charge(reservationId, subscriptionId, purpose, new BigDecimal(amount), 1, "4242", NOW), 7);
        payment.succeed("SIM-1", NOW);
        return payment;
    }

    private static Subscription subscription(long userId) {
        return new Subscription(userId, "Mensuel", NOW.toLocalDate(), NOW.toLocalDate().plusMonths(1), BigDecimal.ONE, NOW);
    }

    private static BillingLookup.ReservationInfo reservation(long id, long userId, String status, String price) {
        return new BillingLookup.ReservationInfo(id, userId, 1, "Parking Centre", "A-01", NOW, NOW.plusHours(2), status, new BigDecimal(price));
    }

    private static PayRequest request() {
        return new PayRequest(5L, "4242 4242 4242 4242", "Test", "12/99");
    }
}
