package ma.emsi.smartpark.auth.service;

import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.security.enterprise.SecurityContext;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Set;
import ma.emsi.smartpark.auth.api.JwtFilter;
import ma.emsi.smartpark.auth.model.User;
import ma.emsi.smartpark.auth.repository.UserRepository;
import ma.emsi.smartpark.common.enums.RoleName;
import ma.emsi.smartpark.common.error.BusinessException;
import ma.emsi.smartpark.contract.UserContext;

/** Donne l'utilisateur connecté aux autres modules : par le jeton de l'API, sinon par la session web. */
@RequestScoped
public class UserContextImpl implements UserContext {

    @Inject
    private SecurityContext securityContext;

    @Inject
    private HttpServletRequest request;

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
            Object apiUserId = request.getAttribute(JwtFilter.USER_ID);
            User found;
            if (apiUserId != null) {
                found = users.findById((Long) apiUserId).orElse(null);
            } else if (securityContext.getCallerPrincipal() != null) {
                found = users.findByEmail(securityContext.getCallerPrincipal().getName()).orElse(null);
            } else {
                throw new BusinessException(401, "NOT_AUTHENTICATED", "Connexion obligatoire");
            }
            // Un compte désactivé perd l'accès tout de suite, même avec une session ou un jeton encore valide
            if (found == null || !found.isEnabled()) {
                throw new BusinessException(401, "NOT_AUTHENTICATED", "Compte introuvable ou désactivé");
            }
            user = found;
        }
        return user;
    }
}
