package ma.emsi.smartpark.common.error;

import jakarta.persistence.OptimisticLockException;
import jakarta.ws.rs.ProcessingException;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.UriInfo;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Transforme toutes les erreurs de l'API en JSON, sans montrer de détail technique. */
@Provider
public class ApiExceptionMapper implements ExceptionMapper<Throwable> {

    private static final Logger LOG = Logger.getLogger(ApiExceptionMapper.class.getName());

    @Context
    private UriInfo uriInfo;

    @Override
    public Response toResponse(Throwable error) {
        String traceId = UUID.randomUUID().toString();
        int status = 500;
        String code = "INTERNAL_ERROR";
        String message = "Erreur interne du serveur";

        Throwable cause = error;
        while (cause != null && !(cause instanceof BusinessException) && !(cause instanceof WebApplicationException)) {
            cause = cause.getCause();
        }
        if (cause == null && hasCause(error, OptimisticLockException.class)) {
            // @Version : quelqu'un a modifié la même ligne en même temps
            cause = new BusinessException(409, "CONCURRENT_UPDATE", "Modifié en même temps par quelqu'un d'autre, réessayez");
        }
        if (cause == null && error instanceof ProcessingException) {
            // JSON illisible ou valeur inconnue (par exemple une catégorie qui n'existe pas)
            cause = new BusinessException(400, "INVALID_JSON", "Corps JSON invalide");
        }
        if (cause == null && hasCause(error, DateTimeParseException.class)) {
            cause = new BusinessException(400, "VALIDATION_ERROR", "Date invalide : format attendu 2026-12-31");
        }
        if (cause instanceof BusinessException business) {
            status = business.getHttpStatus();
            code = business.getCode();
            message = business.getMessage();
        } else if (cause instanceof WebApplicationException web) {
            status = web.getResponse().getStatus();
            code = "HTTP_" + status;
            message = web.getMessage();
        } else {
            LOG.log(Level.SEVERE, "Erreur " + traceId, error);
        }
        ErrorResponse body = new ErrorResponse(Instant.now().toString(), status, code, message, uriInfo.getPath(), traceId);
        return Response.status(status).type(MediaType.APPLICATION_JSON).entity(body).build();
    }

    private static boolean hasCause(Throwable error, Class<? extends Throwable> type) {
        for (Throwable t = error; t != null; t = t.getCause()) {
            if (type.isInstance(t)) {
                return true;
            }
        }
        return false;
    }
}
