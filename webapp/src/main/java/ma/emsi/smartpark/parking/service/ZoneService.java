package ma.emsi.smartpark.parking.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import java.util.List;
import ma.emsi.smartpark.common.error.BusinessException;
import ma.emsi.smartpark.common.persistence.EntityManagers;
import ma.emsi.smartpark.common.validation.RequestValidator;
import ma.emsi.smartpark.contract.SpotCommandService;
import ma.emsi.smartpark.parking.model.Parking;
import ma.emsi.smartpark.parking.model.ParkingZone;
import ma.emsi.smartpark.parking.repository.ParkingRepository;
import ma.emsi.smartpark.parking.repository.ParkingZoneRepository;
import ma.emsi.smartpark.parking.service.dto.ZoneRequest;

/**
 * Zones d'un parking (M2). Administrateur ou gestionnaire du parking.
 * Un parking garde toujours au moins une zone active ; supprimer une zone désactive ses places (via M3).
 */
@ApplicationScoped
@Transactional
public class ZoneService {

    @Inject
    private ParkingRepository parkings;

    @Inject
    private ParkingZoneRepository zones;

    @Inject
    private ParkingService parkingService;

    @Inject
    private RequestValidator validator;

    @Inject
    private SpotCommandService spotCommands;

    @Transactional(Transactional.TxType.SUPPORTS)
    public List<ParkingZone> list(long parkingId) {
        parkingService.get(parkingId);
        return zones.findActiveByParking(parkingId);
    }

    @Transactional(Transactional.TxType.SUPPORTS)
    public ParkingZone get(long zoneId) {
        ParkingZone zone = zones.findById(zoneId).orElseThrow(() -> BusinessException.notFound("Zone introuvable"));
        parkingService.get(zone.getParking().getId());
        return zone;
    }

    public ParkingZone create(long parkingId, ZoneRequest request) {
        parkingService.requireEditor(parkingId);
        validator.validate(request);
        Parking parking = parkings.findById(parkingId).orElseThrow(() -> BusinessException.notFound("Parking introuvable"));
        String code = request.code().trim().toUpperCase();
        if (zones.codeExists(parkingId, code, null)) {
            throw BusinessException.conflict("ZONE_CODE_TAKEN", "Le code de zone " + code + " existe déjà dans ce parking");
        }
        return zones.save(new ParkingZone(parking, code, request.label().trim(), request.floor()));
    }

    public ParkingZone update(long zoneId, ZoneRequest request) {
        ParkingZone zone = zones.findById(zoneId).orElseThrow(() -> BusinessException.notFound("Zone introuvable"));
        long parkingId = zone.getParking().getId();
        parkingService.requireEditor(parkingId);
        validator.validate(request);
        EntityManagers.checkVersion(request.version(), zone.getVersion());
        String code = request.code().trim().toUpperCase();
        if (zones.codeExists(parkingId, code, zoneId)) {
            throw BusinessException.conflict("ZONE_CODE_TAKEN", "Le code de zone " + code + " existe déjà dans ce parking");
        }
        zone.update(code, request.label().trim(), request.floor());
        zones.flush();
        return zone;
    }

    /** Suppression logique. Refusée pour la dernière zone active, ou si une place est réservée ou occupée. */
    public void delete(long zoneId) {
        ParkingZone zone = zones.findById(zoneId).orElseThrow(() -> BusinessException.notFound("Zone introuvable"));
        long parkingId = zone.getParking().getId();
        parkingService.requireEditor(parkingId);
        // Verrou sur le parking : deux suppressions simultanées ne peuvent pas retirer les deux dernières zones.
        parkings.findByIdForUpdate(parkingId);
        if (zones.findActiveByParking(parkingId).size() <= 1) {
            throw BusinessException.conflict("LAST_ZONE", "Un parking doit garder au moins une zone");
        }
        spotCommands.deactivateAllInZone(zoneId);
        zone.markDeleted();
        zones.flush();
    }
}
