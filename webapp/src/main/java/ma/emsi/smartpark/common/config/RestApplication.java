package ma.emsi.smartpark.common.config;

import jakarta.ws.rs.ApplicationPath;
import jakarta.ws.rs.core.Application;

/** Active l'API REST sous /api. Les classes @Path sont détectées toutes seules. */
@ApplicationPath("/api")
public class RestApplication extends Application {
}
