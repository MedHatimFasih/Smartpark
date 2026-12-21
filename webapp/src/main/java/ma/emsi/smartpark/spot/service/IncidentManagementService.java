package ma.emsi.smartpark.spot.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import java.util.List;
import java.util.Set;
import ma.emsi.smartpark.common.enums.IncidentType;
import ma.emsi.smartpark.common.enums.RoleName;
import ma.emsi.smartpark.common.error.BusinessException;
import ma.emsi.smartpark.common.security.AccessGuard;
import ma.emsi.smartpark.common.validation.RequestValidator;
import ma.emsi.smartpark.contract.UserContext;
import ma.emsi.smartpark.spot.model.Incident;
import ma.emsi.smartpark.spot.model.IncidentStatus;
import ma.emsi.smartpark.spot.model.Spot;
import ma.emsi.smartpark.spot.repository.IncidentRepository;
import ma.emsi.smartpark.spot.repository.SpotRepository;
import ma.emsi.smartpark.spot.service.dto.CloseIncidentRequest;
import ma.emsi.smartpark.spot.service.dto.IncidentRequest;

/**
 * Suivi des incidents (M3) : déclaration par un agent ou un gestionnaire, prise en charge et clôture
 * par l'administrateur ou le gestionnaire du parking.
 */
@ApplicationScoped
@Transactional
public class IncidentManagementService {

    @Inject
    private IncidentRepository incidents;

    @Inject
    private IncidentServiceImpl reporter;

    @Inject
    private SpotRepository spots;

    @Inject
    private SpotService spotService;

    @Inject
    private AccessGuard guard;

    @Inject
    private UserContext userContext;

    @Inject
    private RequestValidator validator;

    /** Incidents des parkings de l'utilisateur. parkingId, status, type, text : filtres facultatifs. */
    @Transactional(Transactional.TxType.SUPPORTS)
    public List<Incident> list(Long parkingId, IncidentStatus status, IncidentType type, String text, int max) {
        RoleName role = guard.requireRole(RoleName.ADMIN, RoleName.MANAGER, RoleName.AGENT);
        Set<Long> scope;
        if (parkingId != null) {
            guard.requireParkingAccess(parkingId);
            scope = Set.of(parkingId);
        } else {
            scope = role == RoleName.ADMIN ? null : userContext.assignedParkingIds();
        }
        return incidents.search(scope, status, type, text, Math.min(Math.max(max, 1), 500));
    }

    @Transactional(Transactional.TxType.SUPPORTS)
    public Incident get(long id) {
        Incident incident = incidents.findById(id).orElseThrow(() -> BusinessException.notFound("Incident introuvable"));
        guard.requireRole(RoleName.ADMIN, RoleName.MANAGER, RoleName.AGENT);
        guard.requireParkingAccess(incident.getParkingId());
        return incident;
    }

    /** Déclaration par un agent, un gestionnaire ou l'administrateur, sur un parking de son périmètre. */
    public Incident report(IncidentRequest request) {
        validator.validate(request);
        guard.requireRole(RoleName.ADMIN, RoleName.MANAGER, RoleName.AGENT);
        guard.requireParkingAccess(request.parkingId());
        if (request.spotId() != null) {
            Spot spot = spots.findById(request.spotId()).orElseThrow(() -> BusinessException.notFound("Place introuvable"));
            if (spotService.parkingOf(spot) != request.parkingId()) {
                throw new BusinessException(400, "VALIDATION_ERROR", "Cette place n'appartient pas à ce parking");
            }
        }
        long id = reporter.create(request.parkingId(), request.spotId(), null, null, request.type(), request.description());
        return incidents.findById(id).orElseThrow();
    }

    /** Prise en charge : OPEN → IN_PROGRESS, attribué à l'utilisateur connecté. */
    public Incident takeCharge(long id) {
        Incident incident = manageable(id);
        if (incident.isClosed()) {
            throw BusinessException.conflict("INCIDENT_CLOSED", "Cet incident est déjà clos");
        }
        incident.takeCharge(guard.currentUserId());
        incidents.flush();
        return incident;
    }

    /** Clôture avec un commentaire de résolution. */
    public Incident close(long id, CloseIncidentRequest request) {
        validator.validate(request);
        Incident incident = manageable(id);
        if (incident.isClosed()) {
            throw BusinessException.conflict("INCIDENT_CLOSED", "Cet incident est déjà clos");
        }
        incident.close(guard.currentUserId(), request.resolution().trim());
        incidents.flush();
        return incident;
    }

    private Incident manageable(long id) {
        Incident incident = incidents.findByIdForUpdate(id).orElseThrow(() -> BusinessException.notFound("Incident introuvable"));
        guard.requireRole(RoleName.ADMIN, RoleName.MANAGER);
        guard.requireParkingAccess(incident.getParkingId());
        return incident;
    }
}
