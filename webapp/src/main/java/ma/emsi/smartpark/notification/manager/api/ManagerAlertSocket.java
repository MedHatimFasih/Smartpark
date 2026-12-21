package ma.emsi.smartpark.notification.manager.api;

import jakarta.websocket.CloseReason;
import jakarta.websocket.OnClose;
import jakarta.websocket.OnError;
import jakarta.websocket.OnOpen;
import jakarta.websocket.Session;
import jakarta.websocket.server.ServerEndpoint;
import java.io.IOException;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * WebSocket des alertes : ws(s)://hôte/smartpark/ws/manager/alerts, réservé aux utilisateurs connectés.
 * Le message {"type":"alerts"} ne contient aucune donnée : la page recharge son fil, avec les contrôles d'accès habituels.
 */
@ServerEndpoint("/ws/manager/alerts")
public class ManagerAlertSocket {

    private static final Set<Session> SESSIONS = ConcurrentHashMap.newKeySet();

    @OnOpen
    public void open(Session session) throws IOException {
        if (session.getUserPrincipal() == null) {
            session.close(new CloseReason(CloseReason.CloseCodes.VIOLATED_POLICY, "Connexion obligatoire"));
            return;
        }
        SESSIONS.add(session);
    }

    @OnClose
    public void close(Session session) {
        SESSIONS.remove(session);
    }

    @OnError
    public void error(Session session, Throwable error) {
        SESSIONS.remove(session);
    }

    static void signal() {
        for (Session session : SESSIONS) {
            if (session.isOpen()) {
                session.getAsyncRemote().sendText("{\"type\":\"alerts\"}");
            } else {
                SESSIONS.remove(session);
            }
        }
    }
}
