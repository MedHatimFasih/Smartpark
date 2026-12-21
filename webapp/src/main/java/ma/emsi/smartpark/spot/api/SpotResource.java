package ma.emsi.smartpark.spot.api;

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
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import ma.emsi.smartpark.common.enums.SpotCategory;
import ma.emsi.smartpark.common.enums.SpotStatus;
import ma.emsi.smartpark.common.error.BusinessException;
import ma.emsi.smartpark.contract.SpotCommandService;
import ma.emsi.smartpark.spot.api.dto.HistoryResponse;
import ma.emsi.smartpark.spot.api.dto.SpotResponse;
import ma.emsi.smartpark.spot.service.SpotService;
import ma.emsi.smartpark.spot.service.dto.GenerateSpotsRequest;
import ma.emsi.smartpark.spot.service.dto.ReasonRequest;
import ma.emsi.smartpark.spot.service.dto.SpotRequest;

/** API REST de M3 : /api/spots (plan, création, maintenance, historique, disponibilité). */
@Path("/spots")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class SpotResource {

    @Inject
    private SpotService spotService;

    @Inject
    private SpotCommandService commands;

    @Context
    private UriInfo uriInfo;

    /** Administrateur, gestionnaire ou agent du parking. */
    @GET
    public List<SpotResponse> list(@QueryParam("parkingId") @NotNull Long parkingId,
                                   @QueryParam("zoneId") Long zoneId,
                                   @QueryParam("status") SpotStatus status,
                                   @QueryParam("category") SpotCategory category) {
        return spotService.list(parkingId, zoneId, status, category).stream().map(SpotResponse::of).toList();
    }

    /** Tout utilisateur connecté : places libres par zone et catégorie, maintenant ou sur un créneau (start et end en UTC). */
    @GET
    @Path("/availability")
    public List<SpotService.Availability> availability(@QueryParam("parkingId") @NotNull Long parkingId,
                                                       @QueryParam("start") String start, @QueryParam("end") String end) {
        return spotService.availability(parkingId, dateTime(start), dateTime(end));
    }

    @GET
    @Path("/{id}")
    public SpotResponse get(@PathParam("id") long id) {
        return SpotResponse.of(spotService.get(id));
    }

    /** Administrateur ou gestionnaire : {zoneId, number, category, walkingMeters}. */
    @POST
    public Response create(@Valid SpotRequest request) {
        if (request.zoneId() == null) {
            throw new BusinessException(400, "VALIDATION_ERROR", "zoneId : obligatoire");
        }
        long id = commands.create(request.zoneId(), request.number(), request.category(), request.walkingMeters());
        return Response.created(uriInfo.getAbsolutePathBuilder().path(String.valueOf(id)).build())
                .entity(SpotResponse.of(spotService.get(id))).build();
    }

    /** Création en série. Renvoie {"created": n}. */
    @POST
    @Path("/generate")
    public Map<String, Integer> generate(@Valid GenerateSpotsRequest request) {
        return Map.of("created", commands.generate(request.zoneId(), request.prefix(), request.count(), request.category()));
    }

    @PUT
    @Path("/{id}")
    public SpotResponse update(@PathParam("id") long id, @Valid SpotRequest request) {
        commands.update(id, request.number(), request.category(), request.walkingMeters(), request.version());
        return SpotResponse.of(spotService.get(id));
    }

    /** Suppression logique d'une place LIBRE ou INDISPONIBLE. */
    @DELETE
    @Path("/{id}")
    public Response delete(@PathParam("id") long id) {
        commands.deactivate(id);
        return Response.noContent().build();
    }

    /** LIBRE → INDISPONIBLE. */
    @POST
    @Path("/{id}/maintenance")
    public SpotResponse startMaintenance(@PathParam("id") long id, @Valid ReasonRequest request) {
        return SpotResponse.of(spotService.startMaintenance(id, request));
    }

    /** INDISPONIBLE → LIBRE. */
    @POST
    @Path("/{id}/restore")
    public SpotResponse endMaintenance(@PathParam("id") long id, @Valid ReasonRequest request) {
        return SpotResponse.of(spotService.endMaintenance(id, request));
    }

    @GET
    @Path("/{id}/history")
    public List<HistoryResponse> history(@PathParam("id") long id, @QueryParam("max") @DefaultValue("50") int max) {
        return spotService.history(id, max).stream().map(HistoryResponse::of).toList();
    }

    /** Date illisible : 400, par ApiExceptionMapper. */
    private static LocalDateTime dateTime(String text) {
        return text == null || text.isBlank() ? null : LocalDateTime.parse(text.endsWith("Z") ? text.substring(0, text.length() - 1) : text);
    }
}
