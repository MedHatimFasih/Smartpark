package ma.emsi.smartpark.contract;

import java.util.Set;
import ma.emsi.smartpark.common.enums.RoleName;

/**
 * Utilisateur connecté.
 * Fourni par M1 (Ahmed), utilisé par tous les modules.
 */
public interface UserContext {

    /** Identifiant de l'utilisateur connecté. */
    long currentUserId();

    /** Rôle de l'utilisateur connecté. */
    RoleName currentRole();

    /** Parkings affectés (gestionnaire ou agent). */
    Set<Long> assignedParkingIds();
}
