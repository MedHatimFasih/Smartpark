package ma.emsi.smartpark.payment.api;

import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.util.List;
import ma.emsi.smartpark.contract.dto.PaymentResult;
import ma.emsi.smartpark.payment.service.Plan;
import ma.emsi.smartpark.payment.service.SubscriptionService;
import ma.emsi.smartpark.payment.service.dto.SubscribeRequest;

/** API REST de M8 : /api/subscriptions (formules, abonnement en cours, souscription). */
@Path("/subscriptions")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class SubscriptionResource {

    @Inject
    private SubscriptionService service;

    @GET
    @Path("/plans")
    public List<Plan> plans() {
        return service.plans();
    }

    /** Abonnement actif du conducteur connecté, 204 s'il n'en a pas. */
    @GET
    @Path("/current")
    public Response current() {
        return service.current().map(s -> Response.ok(new Current(s.getId(), s.getPlan(), s.getStartDate().toString(),
                s.getEndDate().toString(), s.getDiscount().toPlainString()))).orElse(Response.noContent()).build();
    }

    @POST
    public PaymentResult subscribe(@Valid SubscribeRequest request) {
        return service.subscribe(request.plan(), request.cardNumber());
    }

    /** Abonnement en cours. */
    public record Current(long id, String plan, String startDate, String endDate, String discount) {
    }
}
