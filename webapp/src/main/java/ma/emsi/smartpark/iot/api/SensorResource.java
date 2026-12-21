package ma.emsi.smartpark.iot.api;

import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.UriInfo;
import java.util.List;
import ma.emsi.smartpark.iot.api.dto.MeasurementResponse;
import ma.emsi.smartpark.iot.api.dto.SensorRequests;
import ma.emsi.smartpark.iot.api.dto.SensorResponse;
import ma.emsi.smartpark.iot.model.Sensor;
import ma.emsi.smartpark.iot.service.SensorService;

/** API REST de M4 : /api/sensors (état, enregistrement, association à une place, historique). Admin et gestionnaire. */
@Path("/sensors")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class SensorResource {

    @Inject
    private SensorService service;

    @Context
    private UriInfo uriInfo;

    @GET
    public List<SensorResponse> list(@QueryParam("parkingId") @NotNull Long parkingId,
                                     @QueryParam("withUnassigned") @DefaultValue("false") boolean withUnassigned) {
        return service.list(parkingId, withUnassigned).stream().map(SensorResponse::of).toList();
    }

    @GET
    @Path("/{id}")
    public SensorResponse get(@PathParam("id") long id) {
        return SensorResponse.of(service.get(id));
    }

    @POST
    public Response register(@Valid SensorRequests.Register request) {
        Sensor sensor = service.register(request.code());
        return Response.created(uriInfo.getAbsolutePathBuilder().path(String.valueOf(sensor.getId())).build())
                .entity(SensorResponse.of(sensor)).build();
    }

    @PUT
    @Path("/{id}/spot")
    public SensorResponse assign(@PathParam("id") long id, @Valid SensorRequests.Assign request) {
        return SensorResponse.of(service.assign(id, request.spotId()));
    }

    @DELETE
    @Path("/{id}/spot")
    public SensorResponse unassign(@PathParam("id") long id) {
        return SensorResponse.of(service.unassign(id));
    }

    @GET
    @Path("/{id}/measurements")
    public List<MeasurementResponse> measurements(@PathParam("id") long id, @QueryParam("max") @DefaultValue("100") int max) {
        return service.measurements(id, max).stream().map(MeasurementResponse::of).toList();
    }
}
