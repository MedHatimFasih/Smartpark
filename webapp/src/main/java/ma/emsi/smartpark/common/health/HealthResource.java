package ma.emsi.smartpark.common.health;

import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/** GET /api/health : 200 si l'application et MySQL fonctionnent, 503 sinon. */
@Path("/health")
@Produces(MediaType.APPLICATION_JSON)
public class HealthResource {

    @Inject
    private HealthService healthService;

    @GET
    public Response health() {
        boolean databaseUp = healthService.isDatabaseUp();
        Map<String, String> body = new LinkedHashMap<>();
        body.put("status", databaseUp ? "UP" : "DOWN");
        body.put("database", databaseUp ? "UP" : "DOWN");
        body.put("time", Instant.now().toString());
        return Response.status(databaseUp ? 200 : 503).entity(body).build();
    }
}
