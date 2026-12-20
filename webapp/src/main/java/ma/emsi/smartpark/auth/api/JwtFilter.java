package ma.emsi.smartpark.auth.api;

import jakarta.annotation.Priority;
import jakarta.inject.Inject;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.ws.rs.Priorities;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.container.ContainerRequestFilter;
import jakarta.ws.rs.container.ResourceInfo;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.ext.Provider;
import java.util.Set;
import ma.emsi.smartpark.auth.service.JwtService;
import ma.emsi.smartpark.common.error.BusinessException;
import ma.emsi.smartpark.common.health.HealthResource;

/**
 * Toute l'API exige « Authorization: Bearer &lt;jeton&gt; », sauf /health et /auth.
 * Le cookie de session web n'est pas accepté ici : un autre site ne peut donc pas appeler l'API à la place du conducteur.
 */
@Provider
@Priority(Priorities.AUTHENTICATION)
public class JwtFilter implements ContainerRequestFilter {

    /** Attribut de requête lu par UserContextImpl. */
    public static final String USER_ID = "smartpark.api.userId";
    private static final Set<Class<?>> PUBLIC = Set.of(HealthResource.class, AuthResource.class);

    @Inject
    private JwtService jwt;

    @Context
    private ResourceInfo resource;

    @Context
    private HttpServletRequest request;

    @Override
    public void filter(ContainerRequestContext context) {
        if (PUBLIC.contains(resource.getResourceClass())) {
            return;
        }
        String header = context.getHeaderString(HttpHeaders.AUTHORIZATION);
        Long userId = header != null && header.startsWith("Bearer ")
                ? jwt.verify(header.substring(7).strip()).orElse(null) : null;
        if (userId == null) {
            throw new BusinessException(401, "NOT_AUTHENTICATED", "Jeton d'accès manquant, invalide ou expiré");
        }
        request.setAttribute(USER_ID, userId);
    }
}
