package ma.emsi.smartpark.spot.api;

import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.UriInfo;
import java.util.List;
import ma.emsi.smartpark.common.enums.IncidentType;
import ma.emsi.smartpark.spot.api.dto.IncidentResponse;
import ma.emsi.smartpark.spot.model.Incident;
import ma.emsi.smartpark.spot.model.IncidentStatus;
import ma.emsi.smartpark.spot.service.IncidentManagementService;
import ma.emsi.smartpark.spot.service.dto.CloseIncidentRequest;
import ma.emsi.smartpark.spot.service.dto.IncidentRequest;

/** API REST de M3 : /api/incidents (déclaration, liste, prise en charge, clôture). */
@Path("/incidents")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class IncidentResource {

    @Inject
    private IncidentManagementService service;

    @Context
    private UriInfo uriInfo;

    @GET
    public List<IncidentResponse> list(@QueryParam("parkingId") Long parkingId,
                                       @QueryParam("status") IncidentStatus status,
                                       @QueryParam("type") IncidentType type,
                                       @QueryParam("q") String text,
                                       @QueryParam("max") @DefaultValue("100") int max) {
        return service.list(parkingId, status, type, text, max).stream().map(IncidentResponse::of).toList();
    }

    @GET
    @Path("/{id}")
    public IncidentResponse get(@PathParam("id") long id) {
        return IncidentResponse.of(service.get(id));
    }

    /** Agent, gestionnaire ou administrateur du parking. */
    @POST
    public Response report(@Valid IncidentRequest request) {
        Incident incident = service.report(request);
        return Response.created(uriInfo.getAbsolutePathBuilder().path(String.valueOf(incident.getId())).build())
                .entity(IncidentResponse.of(incident)).build();
    }

    /** Gestionnaire ou administrateur : prise en charge. */
    @POST
    @Path("/{id}/take")
    public IncidentResponse takeCharge(@PathParam("id") long id) {
        return IncidentResponse.of(service.takeCharge(id));
    }

    /** Gestionnaire ou administrateur : clôture avec {resolution}. */
    @POST
    @Path("/{id}/close")
    public IncidentResponse close(@PathParam("id") long id, @Valid CloseIncidentRequest request) {
        return IncidentResponse.of(service.close(id, request));
    }
}
