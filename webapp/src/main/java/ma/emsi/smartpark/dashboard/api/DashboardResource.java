package ma.emsi.smartpark.dashboard.api;

import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import java.util.List;
import ma.emsi.smartpark.dashboard.model.Overview;
import ma.emsi.smartpark.dashboard.model.PeakHour;
import ma.emsi.smartpark.dashboard.model.Revenue;
import ma.emsi.smartpark.dashboard.service.DashboardService;

/** Indicateurs : administrateur et gestionnaire. parkingId facultatif : tous les parkings visibles sans lui. */
@Path("/dashboard")
@Produces(MediaType.APPLICATION_JSON)
public class DashboardResource {

    @Inject
    private DashboardService service;

    @GET
    @Path("/overview")
    public Overview overview(@QueryParam("parkingId") Long parkingId) {
        return service.overview(parkingId);
    }

    @GET
    @Path("/revenue")
    public Revenue revenue(@QueryParam("parkingId") Long parkingId) {
        return service.revenue(parkingId);
    }

    @GET
    @Path("/peak-hours")
    public List<PeakHour> peakHours(@QueryParam("parkingId") Long parkingId) {
        return service.peakHours(parkingId);
    }
}
