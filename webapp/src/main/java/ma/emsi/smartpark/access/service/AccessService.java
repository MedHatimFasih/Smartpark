package ma.emsi.smartpark.access.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import java.util.logging.Level;
import java.util.logging.Logger;
import ma.emsi.smartpark.common.enums.RoleName;
import ma.emsi.smartpark.common.security.AccessGuard;

/**
 * Point d'entrée des scans (page et API) : droits de l'agent, passage, trace des refus.
 * Sans transaction ici : un refus annule celle du passage, il s'enregistre donc dans la sienne.
 */
@ApplicationScoped
public class AccessService {

    private static final Logger LOG = Logger.getLogger(AccessService.class.getName());

    @Inject
    private AccessGuard guard;

    @Inject
    private PassageService passages;

    @Inject
    private RefusalRecorder refusals;

    /** Agent affecté au parking seulement. Refus du QR : AccessRefused. */
    public PassageResult scan(ScanRequest request) {
        guard.requireRole(RoleName.AGENT);
        guard.requireParkingAccess(request.parkingId());
        long agentId = guard.currentUserId();
        try {
            return passages.pass(request, agentId);
        } catch (AccessRefused refused) {
            try {
                refusals.record(request.parkingId(), agentId, refused);
            } catch (RuntimeException e) {
                LOG.log(Level.SEVERE, "Refus d'accès non enregistré : " + refused.getReason(), e);
            }
            throw refused;
        }
    }
}
