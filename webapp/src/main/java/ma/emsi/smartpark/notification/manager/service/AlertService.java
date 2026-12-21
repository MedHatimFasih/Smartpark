package ma.emsi.smartpark.notification.manager.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import java.util.List;
import ma.emsi.smartpark.common.enums.RoleName;
import ma.emsi.smartpark.common.error.BusinessException;
import ma.emsi.smartpark.common.persistence.EntityManagers;
import ma.emsi.smartpark.common.security.AccessGuard;
import ma.emsi.smartpark.common.validation.RequestValidator;
import ma.emsi.smartpark.notification.manager.model.AlertSetting;
import ma.emsi.smartpark.notification.manager.model.ManagerAlert;
import ma.emsi.smartpark.notification.manager.repository.AlertSettingRepository;
import ma.emsi.smartpark.notification.manager.repository.ManagerAlertRepository;
import ma.emsi.smartpark.notification.manager.service.dto.AlertFilter;
import ma.emsi.smartpark.notification.manager.service.dto.AlertSettingRequest;

/**
 * Fil d'alertes du gestionnaire (ou de l'administrateur) connecté et réglages des alertes.
 * Réglage global : administrateur ; réglage d'un parking : administrateur ou gestionnaire de ce parking.
 */
@ApplicationScoped
@Transactional
public class AlertService {

    @Inject
    private ManagerAlertRepository alerts;

    @Inject
    private AlertSettingRepository settings;

    @Inject
    private RequestValidator validator;

    @Inject
    private AccessGuard guard;

    /** Alertes reçues par l'utilisateur connecté, limitées aux parkings qu'il gère encore. */
    @Transactional(Transactional.TxType.SUPPORTS)
    public List<ManagerAlert> feed() {
        guard.requireRole(RoleName.ADMIN, RoleName.MANAGER);
        return alerts.findForUser(guard.currentUserId()).stream()
                .filter(a -> guard.canAccessParking(a.getParkingId()))
                .toList();
    }

    /** Même fil, filtré : parking, type, gravité, lu / non lu, période. */
    @Transactional(Transactional.TxType.SUPPORTS)
    public List<ManagerAlert> search(AlertFilter filter) {
        guard.requireRole(RoleName.ADMIN, RoleName.MANAGER);
        if (filter.from() != null && filter.to() != null && filter.to().isBefore(filter.from())) {
            throw new BusinessException(400, "VALIDATION_ERROR", "La date de fin précède la date de début");
        }
        if (filter.parkingId() != null) {
            guard.requireParkingAccess(filter.parkingId());
        }
        return alerts.search(guard.currentUserId(), filter).stream()
                .filter(a -> guard.canAccessParking(a.getParkingId()))
                .toList();
    }

    public void markRead(long alertId) {
        guard.requireRole(RoleName.ADMIN, RoleName.MANAGER);
        ManagerAlert alert = alerts.findById(alertId).orElseThrow(() -> BusinessException.notFound("Alerte introuvable"));
        if (alert.getUserId() != guard.currentUserId()) {
            throw AccessGuard.forbidden();
        }
        alert.markRead();
        alerts.flush();
    }

    public int markAllRead() {
        guard.requireRole(RoleName.ADMIN, RoleName.MANAGER);
        return alerts.markAllRead(guard.currentUserId());
    }

    /**
     * Réglage à afficher : celui du parking s'il existe, sinon le global (valeurs reprises pour pré-remplir).
     * parkingId null = réglage global.
     */
    @Transactional(Transactional.TxType.SUPPORTS)
    public AlertSetting setting(Long parkingId) {
        guard.requireRole(RoleName.ADMIN, RoleName.MANAGER);
        if (parkingId == null) {
            return settings.findExact(null).orElseGet(AlertSetting::new);
        }
        guard.requireParkingAccess(parkingId);
        return settings.effective(parkingId);
    }

    /** Crée ou met à jour le réglage du parking (ou le global si parkingId est null). */
    public AlertSetting save(Long parkingId, AlertSettingRequest request) {
        validator.validate(request);
        if (parkingId == null) {
            guard.requireRole(RoleName.ADMIN);
        } else {
            guard.requireRole(RoleName.ADMIN, RoleName.MANAGER);
            guard.requireParkingAccess(parkingId);
        }
        AlertSetting setting = settings.findExact(parkingId)
                .orElseGet(() -> settings.save(AlertSetting.forParking(parkingId, EntityManagers.nowUtc())));
        setting.update(request.occupancyThreshold(), request.sensorOfflineSeconds(), request.cooldownMinutes(),
                request.notifySensorOffline(), request.notifyInconsistency(), request.notifyAccessRefused(),
                request.notifyHighOccupancy(), guard.currentUserId(), EntityManagers.nowUtc());
        settings.flush();
        return setting;
    }
}
