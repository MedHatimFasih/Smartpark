package ma.emsi.smartpark.parking.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.transaction.Transactional;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import ma.emsi.smartpark.common.api.UserRef;
import ma.emsi.smartpark.common.enums.RoleName;
import ma.emsi.smartpark.common.error.BusinessException;
import ma.emsi.smartpark.common.security.AccessGuard;
import ma.emsi.smartpark.common.validation.RequestValidator;
import ma.emsi.smartpark.parking.model.Parking;
import ma.emsi.smartpark.parking.model.ParkingStaff;
import ma.emsi.smartpark.parking.repository.ParkingRepository;
import ma.emsi.smartpark.parking.repository.ParkingStaffRepository;
import ma.emsi.smartpark.parking.service.dto.StaffRequest;

/**
 * Affectation des gestionnaires et agents (M2). Réservée à l'administrateur.
 * Le rôle du compte doit correspondre au rôle d'affectation (un compte = un rôle).
 */
@ApplicationScoped
@Transactional
public class StaffService {

    @Inject
    private ParkingRepository parkings;

    @Inject
    private ParkingStaffRepository staff;

    @Inject
    private ParkingService parkingService;

    @Inject
    private AccessGuard guard;

    @Inject
    private RequestValidator validator;

    @PersistenceContext(unitName = "smartparkPU")
    private EntityManager em;

    /** Affectations d'un parking, visibles par l'administrateur et le personnel du parking. */
    @Transactional(Transactional.TxType.SUPPORTS)
    public List<ParkingStaff> list(long parkingId) {
        guard.requireRole(RoleName.ADMIN, RoleName.MANAGER, RoleName.AGENT);
        parkingService.get(parkingId);
        return staff.findByParking(parkingId);
    }

    public ParkingStaff assign(long parkingId, StaffRequest request) {
        guard.requireRole(RoleName.ADMIN);
        validator.validate(request);
        Parking parking = parkings.findById(parkingId).orElseThrow(() -> BusinessException.notFound("Parking introuvable"));
        Object[] account = staff.findAccountRole(request.userId())
                .orElseThrow(() -> BusinessException.notFound("Compte introuvable"));
        if (!request.staffRole().name().equals(account[0])) {
            throw new BusinessException(400, "ROLE_MISMATCH",
                    "Ce compte n'a pas le rôle " + request.staffRole() + " (un compte = un rôle)");
        }
        if (!Boolean.TRUE.equals(toBoolean(account[1]))) {
            throw new BusinessException(400, "ACCOUNT_DISABLED", "Ce compte est désactivé");
        }
        if (staff.find(request.userId(), parkingId).isPresent()) {
            throw BusinessException.conflict("ALREADY_ASSIGNED", "Ce compte est déjà affecté à ce parking");
        }
        return staff.save(new ParkingStaff(request.userId(), parking, request.staffRole(), guard.currentUserId()));
    }

    public void unassign(long parkingId, long userId) {
        guard.requireRole(RoleName.ADMIN);
        ParkingStaff assignment = staff.find(userId, parkingId)
                .orElseThrow(() -> BusinessException.notFound("Affectation introuvable"));
        staff.delete(assignment);
    }

    /** Noms des comptes, pour l'affichage (lecture seule des tables de M1, sans ses classes). */
    @Transactional(Transactional.TxType.SUPPORTS)
    public Map<Long, UserRef> users(List<Long> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        List<?> rows = em.createNativeQuery("SELECT id, full_name, email FROM user WHERE id IN ("
                        + ids.stream().map(String::valueOf).collect(Collectors.joining(",")) + ")")
                .getResultList();
        return rows.stream().map(r -> UserRef.fromRow((Object[]) r))
                .collect(Collectors.toMap(UserRef::getId, Function.identity()));
    }

    /** Comptes actifs MANAGER et AGENT qu'on peut affecter (administrateur). */
    @Transactional(Transactional.TxType.SUPPORTS)
    public List<UserRef> assignableUsers(RoleName role) {
        guard.requireRole(RoleName.ADMIN);
        List<?> rows = em.createNativeQuery("SELECT u.id, u.full_name, u.email FROM user u JOIN role r ON r.id = u.role_id"
                        + " WHERE u.enabled = TRUE AND r.name IN (?1, ?2) ORDER BY u.full_name")
                .setParameter(1, role == null ? RoleName.MANAGER.name() : role.name())
                .setParameter(2, role == null ? RoleName.AGENT.name() : role.name())
                .getResultList();
        return rows.stream().map(r -> UserRef.fromRow((Object[]) r)).toList();
    }

    private static Boolean toBoolean(Object value) {
        if (value instanceof Boolean b) {
            return b;
        }
        return value instanceof Number n && n.intValue() != 0;
    }
}
