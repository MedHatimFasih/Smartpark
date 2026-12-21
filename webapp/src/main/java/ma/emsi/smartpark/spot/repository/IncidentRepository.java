package ma.emsi.smartpark.spot.repository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.TypedQuery;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import ma.emsi.smartpark.common.enums.IncidentType;
import ma.emsi.smartpark.common.persistence.EntityManagers;
import ma.emsi.smartpark.spot.model.Incident;
import ma.emsi.smartpark.spot.model.IncidentStatus;

/** Accès aux incidents. */
@ApplicationScoped
public class IncidentRepository {

    @PersistenceContext(unitName = "smartparkPU")
    private EntityManager em;

    public Incident save(Incident incident) {
        em.persist(incident);
        EntityManagers.flush(em);
        return incident;
    }

    public void flush() {
        EntityManagers.flush(em);
    }

    public Optional<Incident> findByIdForUpdate(long id) {
        return Optional.ofNullable(em.find(Incident.class, id, LockModeType.PESSIMISTIC_WRITE));
    }

    public Optional<Incident> findById(long id) {
        return Optional.ofNullable(em.find(Incident.class, id));
    }

    /** Incident non clos du même type sur la même place (index ix_incident_spot_open) : évite les doublons d'alerte. */
    public Optional<Incident> findOpen(long spotId, IncidentType type) {
        return em.createQuery("SELECT i FROM Incident i WHERE i.spotId = :spot AND i.type = :type"
                        + " AND i.status <> :closed ORDER BY i.createdAt DESC", Incident.class)
                .setParameter("spot", spotId)
                .setParameter("type", type)
                .setParameter("closed", IncidentStatus.CLOSED)
                .setMaxResults(1)
                .getResultList().stream().findFirst();
    }

    /** Recherche filtrée sur des parkings (null = tous). */
    public List<Incident> search(Collection<Long> parkingIds, IncidentStatus status, IncidentType type, String text, int max) {
        if (parkingIds != null && parkingIds.isEmpty()) {
            return List.of();
        }
        StringBuilder jpql = new StringBuilder("SELECT i FROM Incident i WHERE 1 = 1");
        if (parkingIds != null) {
            jpql.append(" AND i.parkingId IN :parkings");
        }
        if (status != null) {
            jpql.append(" AND i.status = :status");
        }
        if (type != null) {
            jpql.append(" AND i.type = :type");
        }
        boolean hasText = text != null && !text.isBlank();
        if (hasText) {
            jpql.append(" AND LOWER(i.description) LIKE :text");
        }
        TypedQuery<Incident> query = em.createQuery(jpql.append(" ORDER BY i.createdAt DESC").toString(), Incident.class);
        if (parkingIds != null) {
            query.setParameter("parkings", parkingIds);
        }
        if (status != null) {
            query.setParameter("status", status);
        }
        if (type != null) {
            query.setParameter("type", type);
        }
        if (hasText) {
            query.setParameter("text", "%" + text.trim().toLowerCase() + "%");
        }
        return query.setMaxResults(max).getResultList();
    }
}
