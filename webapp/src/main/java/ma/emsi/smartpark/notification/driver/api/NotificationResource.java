package ma.emsi.smartpark.notification.driver.api;

import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PATCH;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import ma.emsi.smartpark.common.enums.NotificationType;
import ma.emsi.smartpark.common.error.BusinessException;
import ma.emsi.smartpark.notification.driver.model.Notification;
import ma.emsi.smartpark.notification.driver.service.DriverNotificationService;
import ma.emsi.smartpark.notification.driver.service.FavoriteParkingService;
import ma.emsi.smartpark.notification.driver.service.FavoriteParkingService.Favorite;

/** /api/notifications : notifications du compte connecté, préférences et parkings favoris. */
@Path("/notifications")
@Consumes(MediaType.APPLICATION_JSON)
@Produces(MediaType.APPLICATION_JSON)
public class NotificationResource {

    public record NotificationDto(long id, NotificationType type, String title, String message, boolean read,
                                  LocalDateTime createdAt) {
        static NotificationDto from(Notification n) {
            return new NotificationDto(n.getId(), n.getType(), n.getTitle(), n.getMessage(), n.isRead(), n.getCreatedAt());
        }
    }

    public record UnreadDto(long unread) {
    }

    public record PreferenceDto(NotificationType type, boolean enabled) {
    }

    @Inject
    private DriverNotificationService notifications;

    @Inject
    private FavoriteParkingService favorites;

    /** Les 100 dernières, de la plus récente à la plus ancienne. createdAt est en UTC. */
    @GET
    public List<NotificationDto> list() {
        return notifications.latest().stream().map(NotificationDto::from).toList();
    }

    @GET
    @Path("/unread-count")
    public UnreadDto unread() {
        return new UnreadDto(notifications.unreadCount());
    }

    @PATCH
    @Path("/{id: [0-9]+}/read")
    public Response markRead(@PathParam("id") long id) {
        notifications.markRead(id);
        return Response.noContent().build();
    }

    @PATCH
    @Path("/read-all")
    public Response markAllRead() {
        notifications.markAllRead();
        return Response.noContent().build();
    }

    @GET
    @Path("/preferences")
    public List<PreferenceDto> preferences() {
        Set<NotificationType> enabled = notifications.enabledTypes();
        return DriverNotificationService.DRIVER_TYPES.stream().map(t -> new PreferenceDto(t, enabled.contains(t))).toList();
    }

    @PUT
    @Path("/preferences")
    public Response setPreference(PreferenceDto body) {
        if (body == null) {
            throw new BusinessException(400, "VALIDATION", "Corps JSON manquant");
        }
        notifications.setEnabled(body.type(), body.enabled());
        return Response.noContent().build();
    }

    @GET
    @Path("/favorites")
    public List<Favorite> favorites() {
        return favorites.list();
    }

    @PUT
    @Path("/favorites/{parkingId: [0-9]+}")
    public Response addFavorite(@PathParam("parkingId") long parkingId) {
        favorites.add(parkingId);
        return Response.noContent().build();
    }

    @DELETE
    @Path("/favorites/{parkingId: [0-9]+}")
    public Response removeFavorite(@PathParam("parkingId") long parkingId) {
        favorites.remove(parkingId);
        return Response.noContent().build();
    }
}
