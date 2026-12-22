package ma.emsi.smartpark.auth.api;

import static ma.emsi.smartpark.auth.api.ApiDtos.required;

import jakarta.inject.Inject;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.net.URI;
import ma.emsi.smartpark.auth.api.ApiDtos.ForgotRequest;
import ma.emsi.smartpark.auth.api.ApiDtos.LoginRequest;
import ma.emsi.smartpark.auth.api.ApiDtos.RefreshRequest;
import ma.emsi.smartpark.auth.api.ApiDtos.RegisterRequest;
import ma.emsi.smartpark.auth.api.ApiDtos.ResetRequest;
import ma.emsi.smartpark.auth.service.LoginService;
import ma.emsi.smartpark.auth.service.PasswordResetService;
import ma.emsi.smartpark.auth.service.RegistrationService;
import ma.emsi.smartpark.auth.service.TokenService;
import ma.emsi.smartpark.auth.service.Tokens;
import ma.emsi.smartpark.common.error.BusinessException;

/** /api/auth : routes publiques (inscription, connexion, jetons, mot de passe oublié). */
@Path("/auth")
@Consumes(MediaType.APPLICATION_JSON)
@Produces(MediaType.APPLICATION_JSON)
public class AuthResource {

    @Inject
    private RegistrationService registration;

    @Inject
    private LoginService loginService;

    @Inject
    private TokenService tokens;

    @Inject
    private PasswordResetService resets;

    @Context
    private HttpServletRequest request;

    @POST
    @Path("/register")
    public Response register(RegisterRequest body) {
        required(body);
        registration.registerDriver(body.fullName(), body.email(), body.password());
        return Response.created(URI.create("users/me")).build();
    }

    /** Mêmes règles que la page de connexion : blocage après 5 échecs et journal d'audit. */
    @POST
    @Path("/login")
    public Tokens login(LoginRequest body) {
        required(body);
        return loginService.login(body.email(), body.password(), request.getRemoteAddr(), request.getHeader("User-Agent"))
                .map(tokens::issue)
                .orElseThrow(() -> new BusinessException(401, "BAD_CREDENTIALS", "E-mail ou mot de passe incorrect"));
    }

    @POST
    @Path("/refresh")
    public Tokens refresh(RefreshRequest body) {
        return tokens.refresh(required(body).refreshToken());
    }

    @POST
    @Path("/logout")
    public Response logout(RefreshRequest body) {
        tokens.revoke(required(body).refreshToken());
        return Response.noContent().build();
    }

    @POST
    @Path("/forgot")
    public Response forgot(ForgotRequest body) {
        resets.request(required(body).email(), PasswordResetService.resetUrl(request), request.getRemoteAddr());
        return Response.accepted().build();
    }

    @POST
    @Path("/reset")
    public Response reset(ResetRequest body) {
        required(body);
        resets.reset(body.token(), body.password());
        return Response.noContent().build();
    }
}
