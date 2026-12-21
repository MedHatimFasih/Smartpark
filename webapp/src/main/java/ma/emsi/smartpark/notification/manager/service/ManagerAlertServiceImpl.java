package ma.emsi.smartpark.notification.manager.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Event;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import ma.emsi.smartpark.common.enums.AlertSeverity;
import ma.emsi.smartpark.common.enums.NotificationType;
import ma.emsi.smartpark.common.persistence.EntityManagers;
import ma.emsi.smartpark.contract.ManagerAlertService;
import ma.emsi.smartpark.contract.ParkingStructureService;
import ma.emsi.smartpark.notification.manager.model.AlertSetting;
import ma.emsi.smartpark.notification.manager.model.ManagerAlert;
import ma.emsi.smartpark.notification.manager.repository.AlertSettingRepository;
import ma.emsi.smartpark.notification.manager.repository.ManagerAlertRepository;

/**
 * Contrat ManagerAlertService (utilisé par M3, M4, M7 et la surveillance d'occupation).
 * Règles : type désactivé pour le parking → aucune alerte ; anti-rafale (cooldown) sur parking + type
 * pour les alertes sans incident (occupation) ; chaque incident est alerté ; une ligne par gestionnaire du parking (à défaut, par administrateur).
 * Les pages ouvertes sont prévenues par WebSocket après le commit (AlertsCreated).
 */
@ApplicationScoped
@Transactional
public class ManagerAlertServiceImpl implements ManagerAlertService {

    @Inject
    private ManagerAlertRepository alerts;

    @Inject
    private AlertSettingRepository settings;

    @Inject
    private ParkingStructureService structure;

    @Inject
    private Event<AlertsCreated> created;

    @Override
    public int alert(long parkingId, Long incidentId, NotificationType type, AlertSeverity severity, String title,
                     String message) {
        if (type == null || severity == null || title == null || title.isBlank()) {
            throw new IllegalArgumentException("Type, gravité et titre de l'alerte obligatoires");
        }
        AlertSetting setting = settings.effective(parkingId);
        if (!setting.isEnabled(type)) {
            return 0;
        }
        LocalDateTime now = EntityManagers.nowUtc();
        if (incidentId == null && setting.getCooldownMinutes() > 0
                && alerts.existsSince(parkingId, type, now.minusMinutes(setting.getCooldownMinutes()))) {
            return 0;
        }
        List<Long> recipients = new ArrayList<>(structure.managerIds(parkingId));
        if (recipients.isEmpty()) {
            recipients.addAll(alerts.activeAdminIds());
        }
        String text = message == null || message.isBlank() ? title : message;
        for (Long userId : recipients) {
            alerts.save(new ManagerAlert(userId, parkingId, incidentId, type, severity, title, text, now));
        }
        if (!recipients.isEmpty()) {
            created.fire(new AlertsCreated(parkingId));
        }
        return recipients.size();
    }
}
