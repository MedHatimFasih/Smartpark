package ma.emsi.smartpark.reservation.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import java.util.List;
import java.util.Optional;
import ma.emsi.smartpark.common.enums.ReservationStatus;
import ma.emsi.smartpark.common.error.BusinessException;
import ma.emsi.smartpark.contract.ReservationAccessService;
import ma.emsi.smartpark.contract.dto.ReservationAccess;
import ma.emsi.smartpark.reservation.model.Reservation;
import ma.emsi.smartpark.reservation.model.ReservationHistory;
import ma.emsi.smartpark.reservation.repository.ReservationLookups;
import ma.emsi.smartpark.reservation.repository.ReservationLookups.SpotLabel;
import ma.emsi.smartpark.reservation.repository.ReservationRepository;

/** Implémentation du contrat ReservationAccessService pour M7. */
@ApplicationScoped
@Transactional
public class ReservationAccessServiceImpl implements ReservationAccessService {

    @Inject
    private ReservationRepository reservations;

    @Inject
    private ReservationLookups lookups;

    @Override
    @Transactional(Transactional.TxType.SUPPORTS)
    public Optional<ReservationAccess> find(long reservationId) {
        return reservations.findById(reservationId).map(this::view);
    }

    @Override
    public Optional<ReservationAccess> lock(long reservationId) {
        return reservations.findByIdForUpdate(reservationId).map(this::view);
    }

    @Override
    public void enter(long reservationId, long agentId) {
        change(reservationId, ReservationStatus.CONFIRMEE, ReservationStatus.EN_COURS, agentId, null);
    }

    @Override
    public void exit(long reservationId, long agentId, String reason) {
        change(reservationId, ReservationStatus.EN_COURS, ReservationStatus.TERMINEE, agentId, reason);
    }

    private void change(long id, ReservationStatus from, ReservationStatus to, long agentId, String reason) {
        Reservation reservation = reservations.findByIdForUpdate(id)
                .orElseThrow(() -> BusinessException.notFound("Réservation introuvable"));
        if (reservation.getStatus() != from) {
            throw BusinessException.conflict("INVALID_STATUS", "Passage impossible : la réservation est " + reservation.getStatus());
        }
        reservation.changeStatus(to);
        reservations.addHistory(new ReservationHistory(id, to, agentId, reason));
    }

    private ReservationAccess view(Reservation r) {
        SpotLabel spot = lookups.spotLabels(List.of(r.getSpotId())).get(r.getSpotId());
        return new ReservationAccess(r.getId(), r.getSpotId(), spot.number(), spot.category(), spot.parkingId(), spot.parkingName(),
                r.getStartTime(), r.getEndTime(), r.getStatus(), r.getGuaranteedPrice(), r.getPricingRuleId());
    }
}
