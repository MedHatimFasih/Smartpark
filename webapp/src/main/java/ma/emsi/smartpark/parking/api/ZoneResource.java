package ma.emsi.smartpark.parking.api;

import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import ma.emsi.smartpark.parking.api.dto.ZoneResponse;
import ma.emsi.smartpark.parking.service.ZoneService;
import ma.emsi.smartpark.parking.service.dto.ZoneRequest;

/** API REST de M2 : /api/zones/{id} (lecture, modification, suppression logique d'une zone). */
@Path("/zones")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class ZoneResource {

    @Inject
    private ZoneService zoneService;

    @GET
    @Path("/{id}")
    public ZoneResponse get(@PathParam("id") long id) {
        return ZoneResponse.of(zoneService.get(id));
    }

    @PUT
    @Path("/{id}")
    public ZoneResponse update(@PathParam("id") long id, @Valid ZoneRequest request) {
        return ZoneResponse.of(zoneService.update(id, request));
    }

    @DELETE
    @Path("/{id}")
    public Response delete(@PathParam("id") long id) {
        zoneService.delete(id);
        return Response.noContent().build();
    }
}
