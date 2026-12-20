package ma.emsi.smartpark.notification.driver.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import jakarta.enterprise.concurrent.ContextService;
import jakarta.enterprise.concurrent.ManagedExecutorService;
import jakarta.enterprise.concurrent.ManagedScheduledExecutorService;
import jakarta.persistence.PersistenceException;
import jakarta.transaction.Status;
import jakarta.transaction.Synchronization;
import jakarta.transaction.TransactionSynchronizationRegistry;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import ma.emsi.smartpark.common.enums.NotificationType;
import ma.emsi.smartpark.notification.driver.model.Notification;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class NotificationServiceImplTest {

    private final NotificationServiceImpl service = new NotificationServiceImpl();
    private final Notification saved = new Notification(7, NotificationType.PAYMENT_SUCCEEDED, "t", "m");

    @BeforeEach
    void prepare() {
        service.executor = mock(ManagedExecutorService.class);
        service.scheduler = mock(ManagedScheduledExecutorService.class);
        service.transactions = mock(TransactionSynchronizationRegistry.class);
        service.context = mock(ContextService.class);
        when(service.context.createContextualProxy(any(Runnable.class), eq(Runnable.class))).thenAnswer(i -> i.getArgument(0));
        service.store = mock(NotificationStore.class);
        service.pusher = mock(NotificationPusher.class);
        // L'exécuteur et le planificateur lancent la tâche tout de suite
        doAnswer(i -> { i.<Runnable>getArgument(0).run(); return null; }).when(service.executor).execute(any());
        doAnswer(i -> { i.<Runnable>getArgument(0).run(); return null; })
                .when(service.scheduler).schedule(any(Runnable.class), anyLong(), any(TimeUnit.class));
    }

    @Test
    void horsTransactionEnregistrePuisEnvoie() {
        when(service.store.save(7, NotificationType.PAYMENT_SUCCEEDED, "Paiement", "OK")).thenReturn(Optional.of(saved));
        service.notifyUser(7, NotificationType.PAYMENT_SUCCEEDED, " Paiement ", "OK");
        verify(service.pusher).deliver(saved);
    }

    @Test
    void dansUneTransactionAttendLaValidation() {
        when(service.transactions.getTransactionKey()).thenReturn("tx");
        when(service.store.save(anyLong(), any(), anyString(), anyString())).thenReturn(Optional.of(saved));
        service.notifyUser(7, NotificationType.RESERVATION_CONFIRMED, "t", "m");
        ArgumentCaptor<Synchronization> sync = ArgumentCaptor.forClass(Synchronization.class);
        verify(service.transactions).registerInterposedSynchronization(sync.capture());
        verify(service.executor, never()).execute(any());

        sync.getValue().afterCompletion(Status.STATUS_ROLLEDBACK);
        verify(service.executor, never()).execute(any());

        sync.getValue().afterCompletion(Status.STATUS_COMMITTED);
        verify(service.pusher).deliver(saved);
    }

    @Test
    void reessaieApresUnEchecPuisReussit() {
        when(service.store.save(anyLong(), any(), anyString(), anyString()))
                .thenThrow(new PersistenceException("base indisponible"))
                .thenReturn(Optional.of(saved));
        service.notifyUser(7, NotificationType.PAYMENT_FAILED, "t", "m");
        verify(service.scheduler).schedule(any(Runnable.class), eq(2L), eq(TimeUnit.SECONDS));
        verify(service.pusher).deliver(saved);
    }

    @Test
    void abandonneApresTroisNouveauxEssais() {
        when(service.store.save(anyLong(), any(), anyString(), anyString())).thenThrow(new PersistenceException("panne"));
        service.notifyUser(7, NotificationType.PAYMENT_FAILED, "t", "m");
        verify(service.store, times(4)).save(anyLong(), any(), anyString(), anyString());
        verify(service.scheduler, times(3)).schedule(any(Runnable.class), anyLong(), any(TimeUnit.class));
        verify(service.pusher, never()).deliver(any());
    }

    @Test
    void typeCoupeNEnvoieRien() {
        when(service.store.save(anyLong(), any(), anyString(), anyString())).thenReturn(Optional.empty());
        service.notifyUser(7, NotificationType.RESERVATION_REMINDER, "t", "m");
        verify(service.pusher, never()).deliver(any());
    }

    @Test
    void raccourcitLesTextesTropLongs() {
        String clipped = NotificationServiceImpl.clip("x".repeat(600), Notification.MESSAGE_MAX);
        assertEquals(500, clipped.length());
        assertTrue(clipped.endsWith("…"));
        assertEquals("", NotificationServiceImpl.clip(null, 120));
    }
}
