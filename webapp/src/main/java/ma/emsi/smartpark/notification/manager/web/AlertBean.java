package ma.emsi.smartpark.notification.manager.web;

import jakarta.annotation.PostConstruct;
import jakarta.faces.view.ViewScoped;
import jakarta.inject.Inject;
import jakarta.inject.Named;
import java.io.Serializable;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import ma.emsi.smartpark.common.enums.AlertSeverity;
import ma.emsi.smartpark.common.enums.NotificationType;
import ma.emsi.smartpark.common.error.BusinessException;
import ma.emsi.smartpark.common.web.FacesMessages;
import ma.emsi.smartpark.common.web.ParkingOption;
import ma.emsi.smartpark.common.web.ParkingOptions;
import ma.emsi.smartpark.notification.manager.model.AlertSetting;
import ma.emsi.smartpark.notification.manager.model.ManagerAlert;
import ma.emsi.smartpark.notification.manager.service.AlertService;
import ma.emsi.smartpark.notification.manager.service.dto.AlertFilter;
import ma.emsi.smartpark.notification.manager.service.dto.AlertSettingRequest;

/**
 * Contrôleur de manager/alerts.xhtml : fil d'alertes (rafraîchi par WebSocket, p:poll en secours) et réglages.
 * Les filtres arrivent en Ajax sans action : ils sont appliqués à la lecture.
 */
@Named
@ViewScoped
public class AlertBean implements Serializable {

    private static final long serialVersionUID = 1L;

    /** Le fil est relu au plus toutes les 5 s (plusieurs lectures par requête Faces). */
    private static final long REFRESH_MILLIS = 5_000;

    @Inject
    private AlertService service;

    @Inject
    private ParkingOptions parkingOptions;

    private List<ParkingOption> parkings = List.of();
    private Map<Long, ParkingOption> parkingById = Map.of();
    private Long parkingId;
    private String severityFilter = "";
    private String typeFilter = "";
    private boolean unreadOnly;

    private List<AlertView> feed = List.of();
    private long loadedAt;

    private LocalDate from;
    private LocalDate to;
    private List<AlertView> results = List.of();
    private AlertFilter resultsFilter;
    private long resultsLoadedAt;

    private Long settingParkingId;
    private SettingForm setting = new SettingForm();

    @PostConstruct
    public void init() {
        try {
            parkings = parkingOptions.forCurrentUser();
            parkingById = parkings.stream().collect(Collectors.toMap(ParkingOption::getId, Function.identity()));
        } catch (BusinessException e) {
            FacesMessages.error(e);
        }
        loadSetting();
    }

    private List<AlertView> feed() {
        long now = System.currentTimeMillis();
        if (now - loadedAt > REFRESH_MILLIS) {
            loadedAt = now;
            try {
                feed = service.feed().stream().map(a -> new AlertView(a, parkingById.get(a.getParkingId()))).toList();
            } catch (BusinessException e) {
                feed = List.of();
                FacesMessages.error(e);
            }
        }
        return feed;
    }

    private void invalidate() {
        loadedAt = 0;
        resultsLoadedAt = 0;
    }

    /** Appelée par la page quand le WebSocket annonce de nouvelles alertes. */
    public void refresh() {
        invalidate();
    }

    /** Fil filtré en base ; relu si un filtre change ou si les données ont plus de 5 s. */
    public List<AlertView> getAlerts() {
        AlertFilter filter = new AlertFilter(parkingId,
                typeFilter == null || typeFilter.isBlank() ? null : NotificationType.valueOf(typeFilter),
                severityFilter == null || severityFilter.isBlank() ? null : AlertSeverity.valueOf(severityFilter),
                unreadOnly ? Boolean.FALSE : null, from, to);
        long now = System.currentTimeMillis();
        if (!filter.equals(resultsFilter) || now - resultsLoadedAt > REFRESH_MILLIS) {
            resultsFilter = filter;
            resultsLoadedAt = now;
            try {
                results = service.search(filter).stream()
                        .map(a -> new AlertView(a, parkingById.get(a.getParkingId()))).toList();
            } catch (BusinessException e) {
                results = List.of();
                FacesMessages.error(e);
            }
        }
        return results;
    }

    public long getUnreadCount() {
        return feed().stream().filter(a -> !a.isRead()).count();
    }

    /** Alertes non lues de cette gravité. */
    public long count(String severity) {
        return feed().stream().filter(a -> !a.isRead() && a.getSeverity().name().equals(severity)).count();
    }

    public void markRead(AlertView alert) {
        try {
            service.markRead(alert.getId());
            invalidate();
        } catch (BusinessException e) {
            FacesMessages.error(e);
        }
    }

    public void markAllRead() {
        try {
            int count = service.markAllRead();
            FacesMessages.info(count + " alerte(s) marquée(s) comme lue(s)");
            invalidate();
        } catch (BusinessException e) {
            FacesMessages.error(e);
        }
    }

    /** Charge le réglage du parking choisi (null = global). */
    public void loadSetting() {
        try {
            setting = SettingForm.of(service.setting(settingParkingId));
        } catch (BusinessException e) {
            setting = new SettingForm();
            FacesMessages.error(e);
        }
    }

    public void saveSetting() {
        try {
            service.save(settingParkingId, setting.toRequest());
            FacesMessages.info(settingParkingId == null ? "Réglage global enregistré" : "Réglage du parking enregistré");
        } catch (BusinessException e) {
            FacesMessages.error(e);
        }
    }

    public List<ParkingOption> getParkings() {
        return parkings;
    }

    public Long getParkingId() {
        return parkingId;
    }

    public void setParkingId(Long parkingId) {
        this.parkingId = parkingId;
    }

    public String getSeverityFilter() {
        return severityFilter;
    }

    public void setSeverityFilter(String severityFilter) {
        this.severityFilter = severityFilter;
    }

    public String getTypeFilter() {
        return typeFilter;
    }

    public void setTypeFilter(String typeFilter) {
        this.typeFilter = typeFilter;
    }

    public boolean isUnreadOnly() {
        return unreadOnly;
    }

    public void setUnreadOnly(boolean unreadOnly) {
        this.unreadOnly = unreadOnly;
    }

    public LocalDate getFrom() {
        return from;
    }

    public void setFrom(LocalDate from) {
        this.from = from;
    }

    public LocalDate getTo() {
        return to;
    }

    public void setTo(LocalDate to) {
        this.to = to;
    }

    public Long getSettingParkingId() {
        return settingParkingId;
    }

    public void setSettingParkingId(Long settingParkingId) {
        this.settingParkingId = settingParkingId;
    }

    public SettingForm getSetting() {
        return setting;
    }

    /** Alerte pour la page. incident est l'identifiant de l'incident lié (null s'il n'y en a pas). */
    public static class AlertView implements Serializable {

        private static final long serialVersionUID = 1L;

        private final long id;
        private final ParkingOption parking;
        private final Long incident;
        private final NotificationType type;
        private final AlertSeverity severity;
        private final String title;
        private final String message;
        private final boolean read;
        private final LocalDateTime createdAt;

        AlertView(ManagerAlert a, ParkingOption parking) {
            this.id = a.getId();
            this.parking = parking;
            this.incident = a.getIncidentId();
            this.type = a.getType();
            this.severity = a.getSeverity();
            this.title = a.getTitle();
            this.message = a.getMessage();
            this.read = a.isRead();
            this.createdAt = a.getCreatedAt();
        }

        public long getId() {
            return id;
        }

        public ParkingOption getParking() {
            return parking;
        }

        public Long getIncident() {
            return incident;
        }

        public NotificationType getType() {
            return type;
        }

        public AlertSeverity getSeverity() {
            return severity;
        }

        public String getTitle() {
            return title;
        }

        public String getMessage() {
            return message;
        }

        public boolean isRead() {
            return read;
        }

        public LocalDateTime getCreatedAt() {
            return createdAt;
        }
    }

    /** Formulaire du réglage d'alerte. */
    public static class SettingForm implements Serializable {

        private static final long serialVersionUID = 1L;

        private int occupancyThreshold = 90;
        private int sensorOfflineSeconds = 90;
        private int cooldownMinutes = 15;
        private boolean notifySensorOffline = true;
        private boolean notifyInconsistency = true;
        private boolean notifyAccessRefused = true;
        private boolean notifyHighOccupancy = true;

        static SettingForm of(AlertSetting s) {
            SettingForm f = new SettingForm();
            f.occupancyThreshold = s.getOccupancyThreshold();
            f.sensorOfflineSeconds = s.getSensorOfflineSeconds();
            f.cooldownMinutes = s.getCooldownMinutes();
            f.notifySensorOffline = s.isNotifySensorOffline();
            f.notifyInconsistency = s.isNotifyInconsistency();
            f.notifyAccessRefused = s.isNotifyAccessRefused();
            f.notifyHighOccupancy = s.isNotifyHighOccupancy();
            return f;
        }

        AlertSettingRequest toRequest() {
            return new AlertSettingRequest(occupancyThreshold, sensorOfflineSeconds, cooldownMinutes, notifySensorOffline,
                    notifyInconsistency, notifyAccessRefused, notifyHighOccupancy);
        }

        public int getOccupancyThreshold() {
            return occupancyThreshold;
        }

        public void setOccupancyThreshold(int occupancyThreshold) {
            this.occupancyThreshold = occupancyThreshold;
        }

        public int getSensorOfflineSeconds() {
            return sensorOfflineSeconds;
        }

        public void setSensorOfflineSeconds(int sensorOfflineSeconds) {
            this.sensorOfflineSeconds = sensorOfflineSeconds;
        }

        public int getCooldownMinutes() {
            return cooldownMinutes;
        }

        public void setCooldownMinutes(int cooldownMinutes) {
            this.cooldownMinutes = cooldownMinutes;
        }

        public boolean isNotifySensorOffline() {
            return notifySensorOffline;
        }

        public void setNotifySensorOffline(boolean notifySensorOffline) {
            this.notifySensorOffline = notifySensorOffline;
        }

        public boolean isNotifyInconsistency() {
            return notifyInconsistency;
        }

        public void setNotifyInconsistency(boolean notifyInconsistency) {
            this.notifyInconsistency = notifyInconsistency;
        }

        public boolean isNotifyAccessRefused() {
            return notifyAccessRefused;
        }

        public void setNotifyAccessRefused(boolean notifyAccessRefused) {
            this.notifyAccessRefused = notifyAccessRefused;
        }

        public boolean isNotifyHighOccupancy() {
            return notifyHighOccupancy;
        }

        public void setNotifyHighOccupancy(boolean notifyHighOccupancy) {
            this.notifyHighOccupancy = notifyHighOccupancy;
        }
    }
}
