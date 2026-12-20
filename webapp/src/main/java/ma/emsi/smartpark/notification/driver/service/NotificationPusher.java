package ma.emsi.smartpark.notification.driver.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.faces.push.Push;
import jakarta.faces.push.PushContext;
import jakarta.inject.Inject;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;
import ma.emsi.smartpark.notification.driver.model.Notification;

/** Envoie une notification déjà enregistrée : dans la page ouverte (WebSocket) et par e-mail simulé. */
@ApplicationScoped
public class NotificationPusher {

    private static final Logger LOG = Logger.getLogger(NotificationPusher.class.getName());

    @Inject
    @Push(channel = "notifications")
    private PushContext push;

    public void deliver(Notification notification) {
        // shortcut: e-mail simulé (V1) dans server.log ; brancher un vrai envoi avant la production
        LOG.info(() -> "E-mail simulé à l'utilisateur " + notification.getUserId() + " : "
                + notification.getTitle() + " - " + notification.getMessage());
        try {
            // Personne en ligne : rien n'est envoyé, la notification attend dans le centre
            push.send(Map.of("title", notification.getTitle(), "message", notification.getMessage()),
                    notification.getUserId());
        } catch (RuntimeException e) {
            LOG.log(Level.WARNING, "Envoi en direct impossible ; la notification reste dans le centre", e);
        }
    }
}
