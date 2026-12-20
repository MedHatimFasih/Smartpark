package ma.emsi.smartpark.notification.manager.api;

import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PATCH;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.util.List;
import java.util.Map;
import ma.emsi.smartpark.notification.manager.api.dto.AlertResponse;
import ma.emsi.smartpark.notification.manager.api.dto.AlertSettingResponse;
import ma.emsi.smartpark.notification.manager.service.AlertService;
import ma.emsi.smartpark.notification.manager.service.dto.AlertSettingRequest;

/** API REST de M9 gestionnaire : /api/manager/alerts et /api/manager/alert-settings. */
@Path("/manager")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class ManagerAlertResource {

    @Inject
    private AlertService service;

    @GET
    @Path("/alerts")
    public List<AlertResponse> alerts(@QueryParam("unread") boolean unreadOnly) {
        return service.feed().stream().filter(a -> !unreadOnly || !a.isRead()).map(AlertResponse::of).toList();
    }

    @PATCH
    @Path("/alerts/{id}/read")
    public Response markRead(@PathParam("id") long id) {
        service.markRead(id);
        return Response.noContent().build();
    }

    @POST
    @Path("/alerts/read-all")
    public Map<String, Integer> markAllRead() {
        return Map.of("updated", service.markAllRead());
    }

    /** Sans parkingId : réglage global. */
    @GET
    @Path("/alert-settings")
    public AlertSettingResponse setting(@QueryParam("parkingId") Long parkingId) {
        return AlertSettingResponse.of(parkingId, service.setting(parkingId));
    }

    @PUT
    @Path("/alert-settings")
    public AlertSettingResponse save(@QueryParam("parkingId") Long parkingId, @Valid AlertSettingRequest request) {
        return AlertSettingResponse.of(parkingId, service.save(parkingId, request));
    }
}
