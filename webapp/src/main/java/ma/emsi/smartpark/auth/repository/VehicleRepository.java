package ma.emsi.smartpark.auth.repository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.PersistenceException;
import java.util.List;
import java.util.Optional;
import ma.emsi.smartpark.auth.model.Vehicle;
import ma.emsi.smartpark.common.error.BusinessException;

/** Requêtes sur les véhicules. */
@ApplicationScoped
public class VehicleRepository {

    @PersistenceContext(unitName = "smartparkPU")
    private EntityManager em;

    public List<Vehicle> findByUser(long userId) {
        return em.createQuery("SELECT v FROM Vehicle v WHERE v.user.id = :userId ORDER BY v.plate", Vehicle.class)
                .setParameter("userId", userId)
                .getResultList();
    }

    /** Vide si le véhicule n'existe pas ou appartient à un autre conducteur. */
    public Optional<Vehicle> findByIdAndUser(long vehicleId, long userId) {
        return em.createQuery("SELECT v FROM Vehicle v WHERE v.id = :id AND v.user.id = :userId", Vehicle.class)
                .setParameter("id", vehicleId)
                .setParameter("userId", userId)
                .getResultList()
                .stream()
                .findFirst();
    }

    public void add(Vehicle vehicle) {
        em.persist(vehicle);
        flush("PLATE_TAKEN", "Cette plaque est déjà enregistrée");
    }

    public void remove(Vehicle vehicle) {
        em.remove(vehicle);
        flush("VEHICLE_IN_USE", "Ce véhicule est lié à une réservation : il ne peut pas être supprimé");
    }

    private void flush(String code, String message) {
        try {
            em.flush();
        } catch (PersistenceException e) {
            if (UserRepository.isConstraintViolation(e)) {
                throw BusinessException.conflict(code, message);
            }
            throw e;
        }
    }
}
