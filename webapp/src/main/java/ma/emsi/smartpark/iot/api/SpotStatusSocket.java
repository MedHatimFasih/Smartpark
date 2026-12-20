package ma.emsi.smartpark.iot.api;

import jakarta.websocket.CloseReason;
import jakarta.websocket.OnClose;
import jakarta.websocket.OnError;
import jakarta.websocket.OnOpen;
import jakarta.websocket.Session;
import jakarta.websocket.server.PathParam;
import jakarta.websocket.server.ServerEndpoint;
import java.io.IOException;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * WebSocket Jakarta : ws(s)://hôte/smartpark/ws/parkings/{parkingId}.
 * Un canal par parking ; seules les sessions connectées (cookie de session) sont acceptées.
 * Messages envoyés : {"spotId":12,"status":"OCCUPEE","ts":"2026-12-20T17:30:00Z"}.
 */
@ServerEndpoint("/ws/parkings/{parkingId}")
public class SpotStatusSocket {

    private static final Logger LOG = Logger.getLogger(SpotStatusSocket.class.getName());
    private static final Map<Long, Set<Session>> CHANNELS = new ConcurrentHashMap<>();

    @OnOpen
    public void open(Session session, @PathParam("parkingId") String parkingId) throws IOException {
        Long id = parse(parkingId);
        if (session.getUserPrincipal() == null || id == null) {
            session.close(new CloseReason(CloseReason.CloseCodes.VIOLATED_POLICY, "Connexion obligatoire"));
            return;
        }
        session.getUserProperties().put("parkingId", id);
        CHANNELS.computeIfAbsent(id, k -> ConcurrentHashMap.newKeySet()).add(session);
    }

    @OnClose
    public void close(Session session) {
        remove(session);
    }

    @OnError
    public void error(Session session, Throwable error) {
        LOG.log(Level.FINE, "WebSocket fermé sur erreur", error);
        remove(session);
    }

    /** Envoie le message à toutes les pages ouvertes sur ce parking. */
    static void broadcast(long parkingId, String json) {
        Set<Session> sessions = CHANNELS.get(parkingId);
        if (sessions == null) {
            return;
        }
        for (Session session : sessions) {
            if (session.isOpen()) {
                session.getAsyncRemote().sendText(json);
            } else {
                sessions.remove(session);
            }
        }
    }

    private static void remove(Session session) {
        Object id = session.getUserProperties().get("parkingId");
        if (id instanceof Long parkingId) {
            Set<Session> sessions = CHANNELS.get(parkingId);
            if (sessions != null) {
                sessions.remove(session);
            }
        }
    }

    private static Long parse(String value) {
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
