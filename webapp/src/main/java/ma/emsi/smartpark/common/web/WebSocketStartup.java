package ma.emsi.smartpark.common.web;

import jakarta.servlet.ServletContextEvent;
import jakarta.servlet.ServletContextListener;
import jakarta.servlet.annotation.WebListener;
import jakarta.websocket.DeploymentException;
import jakarta.websocket.server.ServerContainer;
import java.util.logging.Level;
import java.util.logging.Logger;
import ma.emsi.smartpark.iot.api.SpotStatusSocket;
import ma.emsi.smartpark.notification.manager.api.ManagerAlertSocket;

/** Enregistre les WebSockets : Payara ne détecte pas toujours seul les classes @ServerEndpoint (404 à la connexion). */
@WebListener
public class WebSocketStartup implements ServletContextListener {

    private static final Logger LOG = Logger.getLogger(WebSocketStartup.class.getName());

    @Override
    public void contextInitialized(ServletContextEvent event) {
        ServerContainer container = (ServerContainer) event.getServletContext().getAttribute(ServerContainer.class.getName());
        if (container == null) {
            LOG.warning("WebSocket indisponible : les pages se mettent à jour par intervalle");
            return;
        }
        for (Class<?> endpoint : new Class<?>[] {SpotStatusSocket.class, ManagerAlertSocket.class}) {
            try {
                container.addEndpoint(endpoint);
            } catch (DeploymentException e) {
                // Déjà détecté par Payara
                LOG.log(Level.INFO, "WebSocket non enregistré une seconde fois : {0}", e.getMessage());
            }
        }
    }
}
