package ma.emsi.smartpark.pricing.api;

import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.List;
import ma.emsi.smartpark.common.enums.SpotCategory;
import ma.emsi.smartpark.common.error.BusinessException;
import ma.emsi.smartpark.common.security.AccessGuard;
import ma.emsi.smartpark.pricing.api.dto.QuoteResponse;
import ma.emsi.smartpark.pricing.model.Holiday;
import ma.emsi.smartpark.pricing.model.PricingRule;
import ma.emsi.smartpark.pricing.service.PriceCalculator;
import ma.emsi.smartpark.pricing.service.PricingAdminService;
import ma.emsi.smartpark.pricing.service.PricingServiceImpl;
import ma.emsi.smartpark.pricing.service.dto.HolidayRequest;
import ma.emsi.smartpark.pricing.service.dto.RuleRequest;

/** API REST de M6 : /api/pricing (devis, versions des règles, jours fériés). */
@Path("/pricing")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class PricingResource {

    @Inject
    private PricingServiceImpl pricing;

    @Inject
    private PricingAdminService admin;

    @Inject
    private AccessGuard guard;

    /** Authentifié : devis pour un créneau (dates ISO 8601 UTC, ex. 2026-12-22T17:30). */
    @GET
    @Path("/quote")
    public QuoteResponse quote(@QueryParam("parkingId") @NotNull Long parkingId,
                                                                @QueryParam("category") @NotNull SpotCategory category,
                                                                @QueryParam("start") @NotNull String start,
                                                                @QueryParam("end") @NotNull String end) {
        long driverId = guard.currentUserId();
        LocalDateTime from = dateTime(start);
        pricing.requireParking(parkingId);
        PriceCalculator.Breakdown b = pricing.breakdown(parkingId, category, from, dateTime(end), null, driverId, null);
        return QuoteResponse.of(pricing.applicableRule(parkingId, from).getId(), b);
    }

    /** Versions d'une portée : parkingId absent = règle globale. */
    @GET
    @Path("/rules")
    public List<PricingRule> rules(@QueryParam("parkingId") Long parkingId) {
        return admin.versions(parkingId);
    }

    /** Nouvelle version (201). */
    @POST
    @Path("/rules")
    public Response createRule(@QueryParam("parkingId") Long parkingId, @Valid RuleRequest request) {
        return Response.status(Response.Status.CREATED).entity(admin.createVersion(parkingId, request)).build();
    }

    @GET
    @Path("/holidays")
    public List<Holiday> holidays(@QueryParam("from") String from) {
        return admin.holidays(date(from));
    }

    @POST
    @Path("/holidays")
    public Response addHoliday(@Valid HolidayRequest request) {
        return Response.status(Response.Status.CREATED).entity(admin.addHoliday(request)).build();
    }

    @DELETE
    @Path("/holidays/{id}")
    public Response deleteHoliday(@PathParam("id") long id) {
        admin.deleteHoliday(id);
        return Response.noContent().build();
    }

    private static LocalDate date(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(text);
        } catch (DateTimeParseException e) {
            throw new BusinessException(400, "VALIDATION_ERROR", "Date invalide : " + text + " (format 2026-12-21)");
        }
    }

    private static LocalDateTime dateTime(String value) {
        try {
            return LocalDateTime.parse(value.endsWith("Z") ? value.substring(0, value.length() - 1) : value);
        } catch (DateTimeParseException e) {
            throw new BusinessException(400, "VALIDATION_ERROR", "Date invalide : " + value + " (format 2026-12-22T17:30)");
        }
    }
}
