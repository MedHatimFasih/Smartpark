package ma.emsi.smartpark.access.repository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import ma.emsi.smartpark.access.model.Direction;
import ma.emsi.smartpark.access.model.ParkingSession;

/** Sessions de stationnement, codes à usage unique des QR et journal d'audit des passages. */
@ApplicationScoped
public class AccessRepository {

    /** Code à usage unique d'un QR. */
    public record Nonce(String value, boolean used) {
    }

    @PersistenceContext(unitName = "smartparkPU")
    private EntityManager em;

    public void add(ParkingSession session) {
        em.persist(session);
        em.flush();
    }

    public Optional<ParkingSession> session(long reservationId) {
        return em.createQuery("SELECT s FROM ParkingSession s WHERE s.reservationId = :id", ParkingSession.class)
                .setParameter("id", reservationId).getResultStream().findFirst();
    }

    /** Crée le code s'il n'existe pas encore (un seul par réservation et par sens), puis le relit. */
    public Nonce nonce(long reservationId, Direction direction, String candidate, LocalDateTime expiresAt) {
        em.createNativeQuery("INSERT INTO qr_token (reservation_id, direction, nonce, expires_at) VALUES (?1, ?2, ?3, ?4) "
                        + "ON DUPLICATE KEY UPDATE expires_at = VALUES(expires_at)")
                .setParameter(1, reservationId).setParameter(2, direction.name()).setParameter(3, candidate)
                .setParameter(4, expiresAt).executeUpdate();
        return lockNonce(reservationId, direction).orElseThrow();
    }

    /** Lecture verrouillée : voit un code utilisé par un autre scan validé pendant notre attente. */
    public Optional<Nonce> lockNonce(long reservationId, Direction direction) {
        List<?> rows = em.createNativeQuery("SELECT nonce, used_at FROM qr_token WHERE reservation_id = ?1 AND direction = ?2 FOR UPDATE")
                .setParameter(1, reservationId).setParameter(2, direction.name()).getResultList();
        return rows.stream().map(r -> (Object[]) r).map(c -> new Nonce((String) c[0], c[1] != null)).findFirst();
    }

    public void markUsed(long reservationId, Direction direction, LocalDateTime now) {
        em.createNativeQuery("UPDATE qr_token SET used_at = ?1 WHERE reservation_id = ?2 AND direction = ?3")
                .setParameter(1, now).setParameter(2, reservationId).setParameter(3, direction.name()).executeUpdate();
    }

    /**
     * Montant payé pour le prix de la réservation, vide si rien n'est réglé. Une prolongation peut l'avoir dépassé.
     * shortcut: lit la clé unique settled_key de M8 ; passer par le contrat PaymentService s'il expose un jour cette question.
     */
    public Optional<BigDecimal> paidPrice(long reservationId) {
        List<?> rows = em.createNativeQuery("SELECT amount FROM payment WHERE settled_key = ?1 FOR UPDATE")
                .setParameter(1, reservationId + "-RESERVATION").getResultList();
        return rows.stream().map(r -> (BigDecimal) r).findFirst();
    }

    public void audit(long agentId, String action, boolean success, String details) {
        em.createNativeQuery("INSERT INTO audit_log (user_id, action, result, details, created_at) VALUES (?1, ?2, ?3, ?4, UTC_TIMESTAMP())")
                .setParameter(1, agentId).setParameter(2, action).setParameter(3, success ? "SUCCESS" : "FAILURE")
                .setParameter(4, details.length() > 500 ? details.substring(0, 500) : details).executeUpdate();
    }
}
