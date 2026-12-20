package ma.emsi.smartpark.auth.api;

import static ma.emsi.smartpark.auth.api.ApiDtos.required;

import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.net.URI;
import java.util.List;
import ma.emsi.smartpark.auth.api.ApiDtos.MeResponse;
import ma.emsi.smartpark.auth.api.ApiDtos.ProfileRequest;
import ma.emsi.smartpark.auth.api.ApiDtos.StaffRequest;
import ma.emsi.smartpark.auth.api.ApiDtos.UserDto;
import ma.emsi.smartpark.auth.api.ApiDtos.VehicleDto;
import ma.emsi.smartpark.auth.api.ApiDtos.VehicleRequest;
import ma.emsi.smartpark.auth.service.AdminService;
import ma.emsi.smartpark.auth.service.ProfileService;
import ma.emsi.smartpark.contract.UserContext;

/** /api/users : son profil et ses véhicules ; liste et création des comptes pour l'administrateur. */
@Path("/users")
@Consumes(MediaType.APPLICATION_JSON)
@Produces(MediaType.APPLICATION_JSON)
public class UserResource {

    @Inject
    private ProfileService profile;

    @Inject
    private AdminService admin;

    @Inject
    private UserContext userContext;

    @GET
    @Path("/me")
    public MeResponse me() {
        long userId = userContext.currentUserId();
        return new MeResponse(UserDto.from(profile.find(userId)),
                profile.vehicles(userId).stream().map(VehicleDto::from).toList());
    }

    @PUT
    @Path("/me")
    public MeResponse update(ProfileRequest body) {
        required(body);
        profile.update(userContext.currentUserId(), body.fullName(), body.phone());
        return me();
    }

    @POST
    @Path("/me/vehicles")
    public Response addVehicle(VehicleRequest body) {
        required(body);
        profile.addVehicle(userContext.currentUserId(), body.plate(), body.category(), body.brand());
        return Response.created(URI.create("users/me")).entity(me()).build();
    }

    @DELETE
    @Path("/me/vehicles/{id}")
    public Response removeVehicle(@PathParam("id") long vehicleId) {
        profile.removeVehicle(userContext.currentUserId(), vehicleId);
        return Response.noContent().build();
    }

    /** Administrateur seulement (vérifié par AdminService). */
    @GET
    public List<UserDto> list() {
        return admin.users().stream().map(UserDto::from).toList();
    }

    /** Administrateur seulement : crée un gestionnaire ou un agent. */
    @POST
    public Response create(StaffRequest body) {
        required(body);
        admin.createStaff(body.fullName(), body.email(), body.password(), body.role());
        return Response.status(Response.Status.CREATED).build();
    }
}
