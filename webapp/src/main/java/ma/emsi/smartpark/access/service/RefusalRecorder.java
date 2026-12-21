package ma.emsi.smartpark.access.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import ma.emsi.smartpark.access.repository.AccessRepository;
import ma.emsi.smartpark.common.enums.IncidentType;
import ma.emsi.smartpark.contract.IncidentService;

/** Trace d'un refus : journal d'audit toujours, incident et alerte du gestionnaire (M3, M9) selon la raison. */
@ApplicationScoped
public class RefusalRecorder {

    @Inject
    private AccessRepository access;

    @Inject
    private IncidentService incidents;

    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public void record(long parkingId, long agentId, AccessRefused refused) {
        String text = refused.getMessage() + (refused.getReservationId() == null ? "" : " (réservation n° " + refused.getReservationId() + ")");
        access.audit(agentId, "ACCESS_REFUSED", false, "Parking n° " + parkingId + " : " + text);
        if (refused.getReason().createsIncident()) {
            incidents.report(parkingId, refused.getSpotId(), IncidentType.UNAUTHORIZED_ACCESS, text);
        }
    }
}
