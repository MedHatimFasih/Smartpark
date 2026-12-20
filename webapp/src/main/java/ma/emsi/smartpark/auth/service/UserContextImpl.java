package ma.emsi.smartpark.auth.service;

import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.security.enterprise.SecurityContext;
import java.util.Set;
import ma.emsi.smartpark.auth.model.User;
import ma.emsi.smartpark.auth.repository.UserRepository;
import ma.emsi.smartpark.common.enums.RoleName;
import ma.emsi.smartpark.common.error.BusinessException;
import ma.emsi.smartpark.contract.UserContext;

/** Donne l'utilisateur connecté aux autres modules. */
@RequestScoped
public class UserContextImpl implements UserContext {

    @Inject
    private SecurityContext securityContext;

    @Inject
    private UserRepository users;

    private User user;

    @Override
    public long currentUserId() {
        return currentUser().getId();
    }

    @Override
    public RoleName currentRole() {
        return currentUser().getRole().getName();
    }

    @Override
    public Set<Long> assignedParkingIds() {
        return users.findAssignedParkingIds(currentUserId());
    }

    private User currentUser() {
        if (user == null) {
            if (securityContext.getCallerPrincipal() == null) {
                throw new BusinessException(401, "NOT_AUTHENTICATED", "Connexion obligatoire");
            }
            user = users.findByEmail(securityContext.getCallerPrincipal().getName())
                    .orElseThrow(() -> new BusinessException(401, "NOT_AUTHENTICATED", "Compte introuvable"));
        }
        return user;
    }
}
