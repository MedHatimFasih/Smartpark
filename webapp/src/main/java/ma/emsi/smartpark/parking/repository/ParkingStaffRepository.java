package ma.emsi.smartpark.parking.repository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.util.List;
import java.util.Optional;
import ma.emsi.smartpark.common.persistence.EntityManagers;
import ma.emsi.smartpark.parking.model.ParkingStaff;
import ma.emsi.smartpark.parking.model.ParkingStaffId;
import ma.emsi.smartpark.parking.model.StaffRole;

/** Accès aux affectations du personnel. */
@ApplicationScoped
public class ParkingStaffRepository {

    @PersistenceContext(unitName = "smartparkPU")
    private EntityManager em;

    public ParkingStaff save(ParkingStaff staff) {
        em.persist(staff);
        EntityManagers.flush(em);
        return staff;
    }

    public void delete(ParkingStaff staff) {
        em.remove(staff);
        EntityManagers.flush(em);
    }

    public Optional<ParkingStaff> find(long userId, long parkingId) {
        return Optional.ofNullable(em.find(ParkingStaff.class, new ParkingStaffId(userId, parkingId)));
    }

    public List<ParkingStaff> findByParking(long parkingId) {
        return em.createQuery("SELECT s FROM ParkingStaff s WHERE s.parking.id = :parkingId"
                        + " ORDER BY s.staffRole, s.userId", ParkingStaff.class)
                .setParameter("parkingId", parkingId)
                .getResultList();
    }

    public List<Long> findUserIds(long parkingId, StaffRole role) {
        return em.createQuery("SELECT s.userId FROM ParkingStaff s WHERE s.parking.id = :parkingId"
                        + " AND s.staffRole = :role", Long.class)
                .setParameter("parkingId", parkingId)
                .setParameter("role", role)
                .getResultList();
    }

    /**
     * Rôle et état d'un compte, lus dans les tables de M1 par une requête SQL en lecture seule :
     * M2 n'utilise pas les classes internes de M1. Renvoie [role, enabled] ou vide.
     */
    public Optional<Object[]> findAccountRole(long userId) {
        List<?> rows = em.createNativeQuery("SELECT r.name, u.enabled FROM user u JOIN role r ON r.id = u.role_id WHERE u.id = ?1")
                .setParameter(1, userId)
                .getResultList();
        return rows.isEmpty() ? Optional.empty() : Optional.of((Object[]) rows.get(0));
    }
}
