package ma.emsi.smartpark.payment.api;

import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import ma.emsi.smartpark.common.error.BusinessException;
import ma.emsi.smartpark.contract.dto.PaymentResult;
import ma.emsi.smartpark.payment.api.dto.PaymentResponse;
import ma.emsi.smartpark.payment.service.DriverBillingService;
import ma.emsi.smartpark.payment.service.PaymentAdminService;
import ma.emsi.smartpark.payment.service.dto.PayRequest;
import ma.emsi.smartpark.payment.service.dto.PayableReservation;
import ma.emsi.smartpark.payment.service.dto.RefundRequest;

/**
 * API REST de M8 : /api/payments.
 * Conducteur : /mine, /payable, POST (payer). Administrateur et gestionnaire : liste, remboursement.
 */
@Path("/payments")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class PaymentResource {

    @Inject
    private DriverBillingService driver;

    @Inject
    private PaymentAdminService admin;

    /** Administrateur ou gestionnaire : paiements de la période (dates ISO, incluses). */
    @GET
    public List<PaymentResponse> list(@QueryParam("from") String from, @QueryParam("to") String to) {
        return admin.list(date(from), date(to)).stream()
                .map(r -> PaymentResponse.of(r.payment(), r.driver() == null ? null : r.driver().getId(), r.parkingId()))
                .toList();
    }

    @GET
    @Path("/mine")
    public List<PaymentResponse> mine() {
        return driver.myPayments().stream().map(PaymentResponse::of).toList();
    }

    @GET
    @Path("/payable")
    public List<PayableReservation> payable() {
        return driver.payable();
    }

    /** Paiement d'une réservation par son conducteur. Un refus renvoie 200 avec status FAILED. En-tête Idempotency-Key obligatoire. */
    @POST
    public PaymentResult pay(@HeaderParam("Idempotency-Key") String key, @Valid PayRequest request) {
        return driver.pay(request, key);
    }

    @POST
    @Path("/{id}/refund")
    public PaymentResponse refund(@PathParam("id") long id, @Valid RefundRequest request) {
        return PaymentResponse.of(admin.refund(id, request));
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
}
