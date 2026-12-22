package ma.emsi.smartpark.payment.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Optional;
import ma.emsi.smartpark.common.security.AccessGuard;
import ma.emsi.smartpark.common.validation.RequestValidator;
import ma.emsi.smartpark.payment.model.Payment;
import ma.emsi.smartpark.payment.model.PaymentPurpose;
import ma.emsi.smartpark.payment.model.Subscription;
import ma.emsi.smartpark.payment.model.SubscriptionStatus;
import ma.emsi.smartpark.payment.repository.BillingLookup;
import ma.emsi.smartpark.payment.repository.PaymentRepository;
import ma.emsi.smartpark.payment.repository.SubscriptionRepository;
import ma.emsi.smartpark.payment.service.dto.RefundRequest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

/** Un abonnement remboursé en entier s'arrête ; remboursé en partie, il continue. */
@ExtendWith(MockitoExtension.class)
class PaymentAdminServiceTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 21, 10, 0);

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
    @Mock
    private AccessGuard guard;
    @Spy
    private Payment charge = Payment.charge(null, 3L, PaymentPurpose.SUBSCRIPTION, new BigDecimal("300.00"), 1, "4242", NOW);

    @InjectMocks
    private PaymentAdminService service;

    @Test
    void onlyAFullRefundStopsTheSubscription() {
        LocalDate today = NOW.toLocalDate();
        Subscription subscription = new Subscription(9L, "Mensuel", today, today.plusMonths(1), new BigDecimal("0.15"), NOW);
        charge.succeed("SIM-1", NOW);
        when(charge.getId()).thenReturn(7L);
        when(payments.findByIdForUpdate(7L)).thenReturn(Optional.of(charge));
        when(payments.refundedTotal(anyLong())).thenReturn(BigDecimal.ZERO, new BigDecimal("100.00"));
        when(payments.save(any())).thenAnswer(call -> call.getArgument(0));
        when(subscriptions.findById(3L)).thenReturn(Optional.of(subscription));

        service.refund(7L, new RefundRequest(new BigDecimal("100.00"), "geste"));
        assertEquals(SubscriptionStatus.ACTIVE, subscription.getStatus());
        service.refund(7L, new RefundRequest(new BigDecimal("200.00"), "solde"));
        assertEquals(SubscriptionStatus.CANCELLED, subscription.getStatus());
    }
}
