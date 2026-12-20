package ma.emsi.smartpark.parking.api;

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
import java.util.Map;
import ma.emsi.smartpark.common.api.PageResponse;
import ma.emsi.smartpark.common.api.UserRef;
import ma.emsi.smartpark.common.enums.SpotCategory;
import ma.emsi.smartpark.contract.dto.ParkingSummary;
import ma.emsi.smartpark.parking.api.dto.ParkingResponse;
import ma.emsi.smartpark.parking.api.dto.StaffResponse;
import ma.emsi.smartpark.parking.api.dto.ZoneResponse;
import ma.emsi.smartpark.parking.model.Parking;
import ma.emsi.smartpark.parking.model.ParkingStaff;
import ma.emsi.smartpark.parking.model.ParkingZone;
import ma.emsi.smartpark.parking.service.ParkingService;
import ma.emsi.smartpark.parking.service.StaffService;
import ma.emsi.smartpark.parking.service.ZoneService;
import ma.emsi.smartpark.parking.service.dto.ParkingRequest;
import ma.emsi.smartpark.parking.service.dto.StaffRequest;
import ma.emsi.smartpark.parking.service.dto.ZoneRequest;

/**
 * API REST de M2 : /api/parkings, ses zones et son personnel.
 * Les droits (rôle et périmètre du gestionnaire) sont contrôlés par les services.
 */
@Path("/parkings")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class ParkingResource {

    @Inject
    private ParkingService parkingService;

    @Inject
    private ZoneService zoneService;

    @Inject
    private StaffService staffService;

    @Context
    private UriInfo uriInfo;

    /** Authentifié : liste paginée (conducteur : parkings actifs ; gestionnaire : ses parkings). */
    @GET
    public PageResponse<ParkingResponse> list(@QueryParam("q") String text,
                                              @QueryParam("status") @DefaultValue("ALL") ParkingService.StatusFilter status,
                                              @QueryParam("page") @DefaultValue("0") int page,
                                              @QueryParam("size") @DefaultValue("20") int size) {
        int p = PageResponse.safePage(page);
        int s = PageResponse.safeSize(size);
        List<ParkingResponse> items = parkingService.list(text, status, p, s).stream().map(this::toResponse).toList();
        return new PageResponse<>(items, p, s, parkingService.count(text, status));
    }

    /** Conducteur : parkings actifs proches (lat, lon, radius en mètres, category facultative). */
    @GET
    @Path("/nearby")
    public List<ParkingSummary> nearby(@QueryParam("lat") @NotNull Double latitude,
                                       @QueryParam("lon") @NotNull Double longitude,
                                       @QueryParam("radius") @DefaultValue("2000") int radius,
                                       @QueryParam("category") SpotCategory category) {
        return parkingService.nearby(latitude, longitude, radius, category);
    }

    @GET
    @Path("/{id}")
    public ParkingResponse get(@PathParam("id") long id) {
        return toResponse(parkingService.get(id));
    }

    /** Administrateur : 201 + Location. */
    @POST
    public Response create(@Valid ParkingRequest request) {
        Parking parking = parkingService.create(request);
        return Response.created(uriInfo.getAbsolutePathBuilder().path(String.valueOf(parking.getId())).build())
                .entity(toResponse(parking)).build();
    }

    /** Administrateur ou gestionnaire du parking. */
    @PUT
    @Path("/{id}")
    public ParkingResponse update(@PathParam("id") long id, @Valid ParkingRequest request) {
        return toResponse(parkingService.update(id, request));
    }

    /** Administrateur : {"active": true|false}. */
    @PUT
    @Path("/{id}/active")
    public ParkingResponse setActive(@PathParam("id") long id, Map<String, Boolean> body) {
        boolean active = body != null && Boolean.TRUE.equals(body.get("active"));
        return toResponse(parkingService.setActive(id, active));
    }

    /** Administrateur : suppression logique. */
    @DELETE
    @Path("/{id}")
    public Response delete(@PathParam("id") long id) {
        parkingService.delete(id);
        return Response.noContent().build();
    }

    @GET
    @Path("/{id}/zones")
    public List<ZoneResponse> zones(@PathParam("id") long id) {
        return zoneService.list(id).stream().map(ZoneResponse::of).toList();
    }

    @POST
    @Path("/{id}/zones")
    public Response createZone(@PathParam("id") long id, @Valid ZoneRequest request) {
        ParkingZone zone = zoneService.create(id, request);
        return Response.created(uriInfo.getBaseUriBuilder().path("zones").path(String.valueOf(zone.getId())).build())
                .entity(ZoneResponse.of(zone)).build();
    }

    @GET
    @Path("/{id}/staff")
    public List<StaffResponse> staff(@PathParam("id") long id) {
        List<ParkingStaff> list = staffService.list(id);
        Map<Long, UserRef> users = staffService.users(list.stream().map(ParkingStaff::getUserId).toList());
        return list.stream().map(s -> StaffResponse.of(s, users.get(s.getUserId()))).toList();
    }

    /** Administrateur. */
    @POST
    @Path("/{id}/staff")
    public Response assign(@PathParam("id") long id, @Valid StaffRequest request) {
        ParkingStaff staff = staffService.assign(id, request);
        Map<Long, UserRef> users = staffService.users(List.of(staff.getUserId()));
        return Response.status(Response.Status.CREATED).entity(StaffResponse.of(staff, users.get(staff.getUserId()))).build();
    }

    /** Administrateur. */
    @DELETE
    @Path("/{id}/staff/{userId}")
    public Response unassign(@PathParam("id") long id, @PathParam("userId") long userId) {
        staffService.unassign(id, userId);
        return Response.noContent().build();
    }

    private ParkingResponse toResponse(Parking parking) {
        return ParkingResponse.of(parking, parkingService.capacity(parking.getId()));
    }
}
