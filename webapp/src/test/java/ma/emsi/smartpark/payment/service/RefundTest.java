package ma.emsi.smartpark.payment.service;

import static ma.emsi.smartpark.TestUser.code;
import static ma.emsi.smartpark.TestUser.withId;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import ma.emsi.smartpark.TestUser;
import ma.emsi.smartpark.common.api.UserRef;
import ma.emsi.smartpark.common.enums.NotificationType;
import ma.emsi.smartpark.common.enums.PaymentStatus;
import ma.emsi.smartpark.common.enums.RoleName;
import ma.emsi.smartpark.common.validation.RequestValidator;
import ma.emsi.smartpark.payment.model.Payment;
import ma.emsi.smartpark.payment.model.PaymentPurpose;
import ma.emsi.smartpark.payment.model.Subscription;
import ma.emsi.smartpark.payment.repository.BillingLookup;
import ma.emsi.smartpark.payment.repository.PaymentRepository;
import ma.emsi.smartpark.payment.repository.SubscriptionRepository;
import ma.emsi.smartpark.payment.service.dto.RefundRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** Remboursements : plafond, droits, et remboursement automatique d'une réservation annulée. */
@ExtendWith(MockitoExtension.class)
class RefundTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 21, 10, 0);
    private static final BillingLookup.ReservationInfo RESERVATION = new BillingLookup.ReservationInfo(5, 9, 1, "Parking Centre", "A-01",
            NOW, NOW.plusHours(2), "ANNULEE", new BigDecimal("30.00"));

    @Mock
    private PaymentRepository payments;
    @Mock
    private SubscriptionRepository subscriptions;
    @Mock
    private BillingLookup lookup;
    @Mock
    private DriverNotifier notifier;
    @Mock
    private RequestValidator validator;

    @InjectMocks
    private PaymentAdminService service;

    private final TestUser user = new TestUser();
    private final Payment charge = withId(Payment.charge(5L, null, PaymentPurpose.RESERVATION, new BigDecimal("30.00"), 1, "4242", NOW), 7);

    @BeforeEach
    void connect() {
        user.connectTo(service);
        user.is(RoleName.MANAGER, 1L);
        lenient().when(payments.findByIdForUpdate(7)).thenReturn(Optional.of(charge));
        lenient().when(payments.refundedTotal(7)).thenReturn(BigDecimal.ZERO);
        lenient().when(payments.save(any())).thenAnswer(call -> call.getArgument(0));
        lenient().when(lookup.reservation(5)).thenReturn(Optional.of(RESERVATION));
    }

    @Test
    void neverMoreThanWhatRemains() {
        charge.succeed("SIM-1", NOW);
        when(payments.refundedTotal(7)).thenReturn(new BigDecimal("10.00"));
        assertEquals("REFUND_TOO_HIGH", code(() -> service.refund(7, request("20.01"))));
        service.refund(7, request("20.00"));
        assertEquals(PaymentStatus.REFUNDED, charge.getStatus());
        assertEquals("ALREADY_REFUNDED", code(() -> service.refund(7, request("1.00"))));
        verify(payments, times(1)).save(any());
        verify(notifier).notify(eq(9L), eq(NotificationType.PAYMENT_SUCCEEDED), anyString(), contains("20.00 MAD"));
    }

    @Test
    void onlyASuccessfulPaymentOfTheRightParking() {
        charge.fail("SIM-1", "Refus", NOW);
        assertEquals("NOT_REFUNDABLE", code(() -> service.refund(7, request("1.00"))));
        user.is(RoleName.MANAGER, 2L);
        assertEquals("FORBIDDEN", code(() -> service.refund(7, request("1.00"))));
        user.is(RoleName.AGENT, 1L);
        assertEquals("FORBIDDEN", code(() -> service.refund(7, request("1.00"))));
        assertEquals("NOT_FOUND", code(() -> { user.is(RoleName.ADMIN); service.refund(8, request("1.00")); }));
    }

    @Test
    void cancelledReservationIsRefundedOnce() {
        charge.succeed("SIM-1", NOW);
        when(payments.findChargesForUpdate(5, PaymentPurpose.RESERVATION)).thenReturn(List.of(charge));
        assertEquals(new BigDecimal("30.00"), service.refundCancelled(RESERVATION));
        assertEquals(BigDecimal.ZERO, service.refundCancelled(RESERVATION));
        verify(payments, times(1)).save(any());
    }

    @Test
    void managerSeesOnlyThePaymentsOfItsParkings() {
        Payment other = withId(Payment.charge(6L, null, PaymentPurpose.RESERVATION, BigDecimal.TEN, 1, "4242", NOW), 8);
        Payment subscription = withId(Payment.charge(null, 3L, PaymentPurpose.SUBSCRIPTION, BigDecimal.TEN, 1, "4242", NOW), 9);
        LocalDate day = NOW.toLocalDate();
        when(payments.findBetween(day.atStartOfDay(), day.plusDays(1).atStartOfDay())).thenReturn(List.of(charge, other, subscription));
        when(lookup.reservations(any())).thenReturn(Map.of(5L, RESERVATION,
                6L, new BillingLookup.ReservationInfo(6, 9, 2, "Autre", "B-01", NOW, NOW, "CONFIRMEE", BigDecimal.TEN)));
        when(subscriptions.findAllById(any())).thenReturn(List.of(
                withId(new Subscription(9, "Mensuel", day, day, BigDecimal.ONE, NOW), 3)));
        when(lookup.users(Set.of(9L))).thenReturn(Map.of(9L, new UserRef(9, "Sara", "sara@exemple.test")));

        List<PaymentAdminService.Row> rows = service.list(day, day);
        assertEquals(List.of("Parking Centre"), rows.stream().map(PaymentAdminService.Row::parkingName).toList());
        assertEquals("Sara", rows.get(0).driver().getFullName());
        user.is(RoleName.ADMIN);
        assertEquals(3, service.list(day, day).size());
        assertEquals("VALIDATION_ERROR", code(() -> service.list(day, day.minusDays(1))));
    }

    private static RefundRequest request(String amount) {
        return new RefundRequest(new BigDecimal(amount), "geste");
    }
}
