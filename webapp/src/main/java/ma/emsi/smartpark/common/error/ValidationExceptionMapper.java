package ma.emsi.smartpark.common.error;

import jakarta.validation.ConstraintViolationException;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.UriInfo;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;
import java.time.Instant;
import java.util.UUID;
import java.util.stream.Collectors;

/** Erreurs de Bean Validation (@Valid sur l'API) : 400 au format JSON commun. */
@Provider
public class ValidationExceptionMapper implements ExceptionMapper<ConstraintViolationException> {

    @Context
    private UriInfo uriInfo;

    @Override
    public Response toResponse(ConstraintViolationException error) {
        String message = error.getConstraintViolations().stream()
                .map(v -> lastNode(v.getPropertyPath().toString()) + " : " + v.getMessage())
                .sorted()
                .collect(Collectors.joining(" ; "));
        ErrorResponse body = new ErrorResponse(Instant.now().toString(), 400, "VALIDATION_ERROR", message,
                uriInfo.getPath(), UUID.randomUUID().toString());
        return Response.status(400).type(MediaType.APPLICATION_JSON).entity(body).build();
    }

    private static String lastNode(String path) {
        int dot = path.lastIndexOf('.');
        return dot < 0 ? path : path.substring(dot + 1);
    }
}
