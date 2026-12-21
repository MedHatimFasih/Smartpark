package ma.emsi.smartpark.reservation.api;

import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.math.BigDecimal;
import java.net.URI;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import ma.emsi.smartpark.common.enums.ReservationStatus;
import ma.emsi.smartpark.common.enums.SpotCategory;
import ma.emsi.smartpark.common.error.BusinessException;
import ma.emsi.smartpark.contract.dto.PaymentResult;
import ma.emsi.smartpark.contract.dto.QrCode;
import ma.emsi.smartpark.reservation.model.Reservation;
import ma.emsi.smartpark.reservation.model.ReservationHistory;
import ma.emsi.smartpark.reservation.repository.ReservationLookups.SpotLabel;
import ma.emsi.smartpark.reservation.service.ReservationService;
import ma.emsi.smartpark.reservation.service.ReservationService.Booking;
import ma.emsi.smartpark.reservation.service.ReservationService.ReservationRequest;
import ma.emsi.smartpark.reservation.service.ScoringService.Scored;

/** /api/reservations. Toutes les dates sont en UTC (ISO 8601, sans fuseau). */
@Path("/reservations")
@Consumes(MediaType.APPLICATION_JSON)
@Produces(MediaType.APPLICATION_JSON)
public class ReservationResource {

    public record CreateRequest(Long vehicleId, LocalDateTime start, LocalDateTime end, Double latitude, Double longitude,
                                Long parkingId, String profile, Integer radiusMeters) {
    }

    public record ExtendRequest(LocalDateTime end) {
    }

    public record PenaltyPayment(String cardNumber) {
    }

    public record ReservationDto(long id, long vehicleId, String plate, long spotId, String spotNumber, Long parkingId,
                                 String parkingName, LocalDateTime start, LocalDateTime end, ReservationStatus status,
                                 BigDecimal guaranteedPrice, LocalDateTime createdAt) {
        static ReservationDto from(Reservation r, Map<Long, SpotLabel> spots, Map<Long, String> plates) {
            SpotLabel s = spots.get(r.getSpotId());
            return new ReservationDto(r.getId(), r.getVehicleId(), plates.get(r.getVehicleId()), r.getSpotId(),
                    s == null ? null : s.number(), s == null ? null : s.parkingId(), s == null ? null : s.parkingName(),
                    r.getStartTime(), r.getEndTime(), r.getStatus(), r.getGuaranteedPrice(), r.getCreatedAt());
        }
    }

    public record HistoryDto(ReservationStatus status, Long authorId, String reason, LocalDateTime changedAt) {
        static HistoryDto from(ReservationHistory h) {
            return new HistoryDto(h.getStatus(), h.getAuthorId(), h.getReason(), h.getChangedAt());
        }
    }

    public record AlternativeDto(long spotId, String spotNumber, long parkingId, String parkingName, SpotCategory category,
                                 BigDecimal total, double score) {
        static AlternativeDto from(Scored s) {
            var c = s.candidate();
            return new AlternativeDto(c.spotId(), c.spotNumber(), c.parkingId(), c.parkingName(), c.category(), c.total(), s.score());
        }
    }

    public record BookingDto(ReservationDto reservation, List<AlternativeDto> alternatives) {
    }

    /** qr : seulement pour le conducteur ; null si la réservation est finie. noShowPenalty : à payer, sinon null. */
    public record DetailDto(ReservationDto reservation, List<HistoryDto> history, QrCode qr, BigDecimal noShowPenalty) {
    }

    @Inject
    private ReservationService service;

    /** Réserve la meilleure place. En-tête Idempotency-Key obligatoire : un même envoi répété rend la même réservation (200). */
    @POST
    public Response create(@HeaderParam("Idempotency-Key") String key, CreateRequest body) {
        if (body == null || body.vehicleId() == null) {
            throw new BusinessException(400, "VALIDATION", "Véhicule et créneau obligatoires");
        }
        Booking booking = service.reserve(new ReservationRequest(body.vehicleId(), body.start(), body.end(), body.latitude(),
                body.longitude(), body.parkingId(), body.profile(), body.radiusMeters()), key);
        Reservation r = booking.reservation();
        BookingDto dto = new BookingDto(ReservationDto.from(r, service.spotLabels(List.of(r)), service.plates(List.of(r))),
                booking.alternatives().stream().map(AlternativeDto::from).toList());
        return booking.replayed() ? Response.ok(dto).build()
                : Response.created(URI.create("reservations/" + r.getId())).entity(dto).build();
    }

    @GET
    public List<ReservationDto> list() {
        List<Reservation> list = service.list();
        Map<Long, SpotLabel> spots = service.spotLabels(list);
        Map<Long, String> plates = service.plates(list);
        return list.stream().map(r -> ReservationDto.from(r, spots, plates)).toList();
    }

    @GET
    @Path("/{id: [0-9]+}")
    public DetailDto get(@PathParam("id") long id) {
        Reservation r = service.get(id);
        return new DetailDto(ReservationDto.from(r, service.spotLabels(List.of(r)), service.plates(List.of(r))),
                service.history(List.of(id)).stream().map(HistoryDto::from).toList(), service.qr(r).orElse(null),
                service.noShowPenalties(List.of(r)).get(id));
    }

    @DELETE
    @Path("/{id: [0-9]+}")
    public Response cancel(@PathParam("id") long id, @QueryParam("reason") String reason) {
        service.cancel(id, reason);
        return Response.noContent().build();
    }

    /** Pénalité d'absence d'une réservation expirée. Un refus de la carte renvoie 200 avec status FAILED. */
    @POST
    @Path("/{id: [0-9]+}/no-show-payment")
    public PaymentResult payNoShow(@PathParam("id") long id, PenaltyPayment body) {
        return service.payNoShow(id, body == null ? null : body.cardNumber());
    }

    /** [S] Prolonger : nouvelle fin en UTC. */
    @POST
    @Path("/{id: [0-9]+}/extend")
    public DetailDto extend(@PathParam("id") long id, ExtendRequest body) {
        if (body == null) {
            throw new BusinessException(400, "VALIDATION", "Nouvelle fin obligatoire");
        }
        service.extend(id, body.end());
        return get(id);
    }
}
