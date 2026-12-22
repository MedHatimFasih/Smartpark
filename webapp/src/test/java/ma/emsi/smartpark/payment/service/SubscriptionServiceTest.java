package ma.emsi.smartpark.payment.service;

import static ma.emsi.smartpark.TestUser.code;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.Optional;
import ma.emsi.smartpark.TestUser;
import ma.emsi.smartpark.common.enums.PaymentStatus;
import ma.emsi.smartpark.common.enums.RoleName;
import ma.emsi.smartpark.contract.dto.PaymentResult;
import ma.emsi.smartpark.payment.model.Subscription;
import ma.emsi.smartpark.payment.model.SubscriptionStatus;
import ma.emsi.smartpark.payment.repository.BillingLookup;
import ma.emsi.smartpark.payment.repository.SubscriptionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** Abonnement : un seul actif, arrêté si le paiement est refusé. */
@ExtendWith(MockitoExtension.class)
class SubscriptionServiceTest {

    @Mock
    private SubscriptionRepository subscriptions;
    @Mock
    private BillingLookup lookup;
    @Mock
    private PaymentProcessor processor;

    @InjectMocks
    private SubscriptionService service;

    private final TestUser user = new TestUser();

    @BeforeEach
    void connect() {
        user.connectTo(service);
        user.is(RoleName.DRIVER);
        lenient().when(subscriptions.save(any())).thenAnswer(call -> call.getArgument(0));
    }

    @Test
    void quarterlyPlanLastsThreeMonthsAndCostsItsPrice() {
        Subscription subscription = subscribe(PaymentStatus.SUCCEEDED);
        verify(processor).chargeSubscription(subscription, new BigDecimal("810.00"), SimulatedPaymentGateway.DEFAULT_TEST_CARD);
        assertEquals(subscription.getStartDate().plusMonths(3).minusDays(1), subscription.getEndDate());
        assertEquals(SubscriptionStatus.ACTIVE, subscription.getStatus());
    }

    @Test
    void refusedPaymentStopsTheSubscription() {
        assertEquals(SubscriptionStatus.CANCELLED, subscribe(PaymentStatus.FAILED).getStatus());
    }

    @Test
    void secondSubscriptionOrUnknownPlanIsRefused() {
        assertEquals("VALIDATION_ERROR", code(() -> service.subscribe("GRATUIT", null)));
        when(subscriptions.findActiveForUpdate(eq(TestUser.ID), any())).thenReturn(Optional.of(mock(Subscription.class)));
        assertEquals("ALREADY_SUBSCRIBED", code(() -> service.subscribe("MENSUEL", null)));
        user.is(RoleName.MANAGER, 1L);
        assertEquals("FORBIDDEN", code(() -> service.subscribe("MENSUEL", null)));
        verifyNoInteractions(processor);
    }

    private Subscription subscribe(PaymentStatus status) {
        when(processor.chargeSubscription(any(), any(), anyString())).thenReturn(new PaymentResult(7, status, ""));
        assertEquals(status, service.subscribe("trimestriel", " ").status());
        ArgumentCaptor<Subscription> saved = ArgumentCaptor.forClass(Subscription.class);
        verify(subscriptions).save(saved.capture());
        return saved.getValue();
    }
}
