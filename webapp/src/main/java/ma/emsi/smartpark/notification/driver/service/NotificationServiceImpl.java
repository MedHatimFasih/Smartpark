package ma.emsi.smartpark.notification.driver.service;

import jakarta.annotation.Resource;
import jakarta.enterprise.concurrent.ContextService;
import jakarta.enterprise.concurrent.ManagedExecutorService;
import jakarta.enterprise.concurrent.ManagedScheduledExecutorService;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Status;
import jakarta.transaction.Synchronization;
import jakarta.transaction.TransactionSynchronizationRegistry;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;
import ma.emsi.smartpark.common.enums.NotificationType;
import ma.emsi.smartpark.contract.NotificationService;
import ma.emsi.smartpark.notification.driver.model.Notification;

/**
 * Envoi des notifications pour tous les modules, sans bloquer l'appelant.
 * Appelé dans une transaction, l'envoi part seulement si elle est validée :
 * une réservation annulée par une erreur ne produit pas de « réservation confirmée ».
 */
@ApplicationScoped
public class NotificationServiceImpl implements NotificationService {

    /** Attente avant chaque nouvel essai d'enregistrement, en secondes. */
    static final long[] RETRY_DELAYS = {2, 10, 60};
    private static final Logger LOG = Logger.getLogger(NotificationServiceImpl.class.getName());

    @Resource
    ManagedExecutorService executor;

    @Resource
    ManagedScheduledExecutorService scheduler;

    @Resource
    ContextService context;

    @Resource
    TransactionSynchronizationRegistry transactions;

    @Inject
    NotificationStore store;

    @Inject
    NotificationPusher pusher;

    @Override
    public void notifyUser(long userId, NotificationType type, String title, String message) {
        Objects.requireNonNull(type, "type");
        String safeTitle = clip(title, Notification.TITLE_MAX);
        String safeMessage = clip(message, Notification.MESSAGE_MAX);
        // Contexte de l'application capturé maintenant : après la fin d'une transaction, il n'existe plus
        Runnable send = context.createContextualProxy(() -> attempt(userId, type, safeTitle, safeMessage, 0), Runnable.class);

        if (transactions.getTransactionKey() == null) {
            executor.execute(send);
            return;
        }
        transactions.registerInterposedSynchronization(new Synchronization() {
            @Override
            public void beforeCompletion() {
            }

            @Override
            public void afterCompletion(int status) {
                if (status == Status.STATUS_COMMITTED) {
                    executor.execute(send);
                }
            }
        });
    }

    void attempt(long userId, NotificationType type, String title, String message, int failures) {
        Optional<Notification> saved;
        try {
            saved = store.save(userId, type, title, message);
        } catch (RuntimeException e) {
            if (failures < RETRY_DELAYS.length) {
                LOG.log(Level.WARNING, "Notification non enregistrée, nouvel essai dans " + RETRY_DELAYS[failures] + " s", e);
                scheduler.schedule(() -> attempt(userId, type, title, message, failures + 1), RETRY_DELAYS[failures], TimeUnit.SECONDS);
            } else {
                LOG.log(Level.SEVERE, "Notification perdue après " + (failures + 1) + " essais : utilisateur "
                        + userId + ", " + type + ", " + title, e);
            }
            return;
        }
        saved.ifPresent(pusher::deliver);
    }

    static String clip(String text, int max) {
        String value = text == null ? "" : text.strip();
        return value.length() <= max ? value : value.substring(0, max - 1) + "…";
    }
}
