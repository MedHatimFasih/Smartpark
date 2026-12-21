package ma.emsi.smartpark.access.api;

import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import ma.emsi.smartpark.access.model.Direction;
import ma.emsi.smartpark.access.service.AccessService;
import ma.emsi.smartpark.access.service.PassageResult;
import ma.emsi.smartpark.access.service.PassageResult.Outcome;
import ma.emsi.smartpark.access.service.ScanRequest;
import ma.emsi.smartpark.common.error.BusinessException;

/** Passages validés par l'agent. Chemin précis (entry|exit) : le reste de /reservations appartient à M5. */
@Path("/reservations/{id: [0-9]+}/{direction: entry|exit}")
@Consumes(MediaType.APPLICATION_JSON)
@Produces(MediaType.APPLICATION_JSON)
public class AccessResource {

    /** cardNumber et payLater : sortie seulement. */
    public record ScanBody(Long parkingId, String token, String cardNumber, Boolean payLater) {

        /** Sans le jeton ni la carte. */
        @Override
        public String toString() {
            return "ScanBody[parkingId=" + parkingId + "]";
        }
    }

    @Inject
    private AccessService access;

    /** 200 : passage enregistré. 402 : reste à payer, sortie non enregistrée. 400 ou 409 : refus. */
    @POST
    public Response pass(@PathParam("id") long id, @PathParam("direction") String direction, ScanBody body) {
        if (body == null || body.parkingId() == null || body.token() == null) {
            throw new BusinessException(400, "VALIDATION_ERROR", "Parking et jeton obligatoires");
        }
        PassageResult result = access.scan(new ScanRequest(body.parkingId(), body.token(),
                "entry".equals(direction) ? Direction.ENTRY : Direction.EXIT, id,
                body.cardNumber(), Boolean.TRUE.equals(body.payLater())));
        return Response.status(result.outcome() == Outcome.PAYMENT_REQUIRED ? 402 : 200).entity(result).build();
    }
}
