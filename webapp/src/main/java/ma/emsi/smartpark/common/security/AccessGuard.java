package ma.emsi.smartpark.common.security;

import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import java.util.Arrays;
import ma.emsi.smartpark.common.enums.RoleName;
import ma.emsi.smartpark.common.error.BusinessException;
import ma.emsi.smartpark.contract.UserContext;

/**
 * Contrôle des droits dans la couche métier : rôle, puis périmètre du gestionnaire ou de l'agent.
 * Passe seulement par le contrat UserContext (M1), jamais par les classes de M1.
 */
@RequestScoped
public class AccessGuard {

    @Inject
    private UserContext userContext;

    /** 401 sans connexion, 403 si le rôle n'est pas dans la liste. */
    public RoleName requireRole(RoleName... allowed) {
        RoleName role = userContext.currentRole();
        if (Arrays.stream(allowed).noneMatch(r -> r == role)) {
            throw forbidden();
        }
        return role;
    }

    /** ADMIN : tous les parkings. MANAGER et AGENT : seulement leurs parkings affectés. Autres rôles : 403. */
    public void requireParkingAccess(long parkingId) {
        if (!canAccessParking(parkingId)) {
            throw forbidden();
        }
    }

    /** Même règle que requireParkingAccess, sans exception. */
    public boolean canAccessParking(long parkingId) {
        RoleName role = userContext.currentRole();
        if (role == RoleName.ADMIN) {
            return true;
        }
        if (role == RoleName.MANAGER || role == RoleName.AGENT) {
            return userContext.assignedParkingIds().contains(parkingId);
        }
        return false;
    }

    public boolean isAdmin() {
        return userContext.currentRole() == RoleName.ADMIN;
    }

    public long currentUserId() {
        return userContext.currentUserId();
    }

    public RoleName currentRole() {
        return userContext.currentRole();
    }

    /** Utilisateur connecté, ou null pour un appel du système (tâche planifiée, MQTT). */
    public Long currentUserIdOrNull() {
        try {
            return userContext.currentUserId();
        } catch (RuntimeException e) {
            return null;
        }
    }

    public static BusinessException forbidden() {
        return new BusinessException(403, "FORBIDDEN", "Action non autorisée pour votre rôle ou ce parking");
    }
}
