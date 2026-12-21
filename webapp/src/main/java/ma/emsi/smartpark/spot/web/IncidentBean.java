package ma.emsi.smartpark.spot.web;

import jakarta.annotation.PostConstruct;
import jakarta.faces.view.ViewScoped;
import jakarta.inject.Inject;
import jakarta.inject.Named;
import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import ma.emsi.smartpark.common.api.UserRef;
import ma.emsi.smartpark.common.enums.IncidentType;
import ma.emsi.smartpark.common.error.BusinessException;
import ma.emsi.smartpark.common.web.FacesMessages;
import ma.emsi.smartpark.common.web.ParkingOption;
import ma.emsi.smartpark.common.web.ParkingOptions;
import ma.emsi.smartpark.spot.model.Incident;
import ma.emsi.smartpark.spot.model.IncidentStatus;
import ma.emsi.smartpark.spot.model.Spot;
import ma.emsi.smartpark.spot.service.IncidentManagementService;
import ma.emsi.smartpark.spot.service.SpotService;
import ma.emsi.smartpark.spot.service.dto.CloseIncidentRequest;
import ma.emsi.smartpark.spot.service.dto.IncidentRequest;

/**
 * Contrôleur de manager/incidents.xhtml (liste filtrée, prise en charge, clôture) et de agent/incidents.xhtml (déclaration).
 * statusFilter : "" = ouverts et en cours (par défaut), "ALL" = tous, sinon un état.
 */
@Named
@ViewScoped
public class IncidentBean implements Serializable {

    private static final long serialVersionUID = 1L;
    private static final int MAX_ROWS = 300;

    @Inject
    private IncidentManagementService service;

    @Inject
    private SpotService spotService;

    @Inject
    private ParkingOptions parkingOptions;

    private List<ParkingOption> parkings = List.of();
    /** null = tous mes parkings. */
    private Long parkingId;
    private String statusFilter = "";
    private String typeFilter = "";
    private String search;
    private List<IncidentView> all = List.of();
    private IncidentView selected;
    private String resolution;
    private IncidentDraft draft = new IncidentDraft();

    @PostConstruct
    public void init() {
        try {
            parkings = parkingOptions.forCurrentUser();
            refresh();
        } catch (BusinessException e) {
            FacesMessages.error(e);
        }
    }

    public void refresh() {
        try {
            all = toViews(service.list(null, null, null, null, MAX_ROWS));
            if (selected != null) {
                long id = selected.getId();
                selected = all.stream().filter(i -> i.getId() == id).findFirst().orElse(selected);
            }
        } catch (BusinessException e) {
            FacesMessages.error(e);
        }
    }

    private boolean matchesStatus(IncidentView i) {
        if (statusFilter == null || statusFilter.isEmpty()) {
            return i.getStatus() != IncidentStatus.CLOSED;
        }
        return "ALL".equals(statusFilter) || i.getStatus().name().equals(statusFilter);
    }

    /** Nombre d'incidents dans cet état (avec les filtres parking, type et texte). */
    public long count(String status) {
        return filtered().filter(i -> i.getStatus().name().equals(status)).count();
    }

    /** Filtres parking, type et texte appliqués à la volée (la page les envoie en Ajax, sans action). */
    private java.util.stream.Stream<IncidentView> filtered() {
        String text = search == null ? "" : search.trim().toLowerCase();
        return all.stream()
                .filter(i -> parkingId == null || i.getParking().getId() == parkingId)
                .filter(i -> typeFilter == null || typeFilter.isEmpty() || i.getType().name().equals(typeFilter))
                .filter(i -> text.isEmpty() || i.getDescription().toLowerCase().contains(text)
                        || String.valueOf(i.getId()).equals(text)
                        || (i.getSpot() != null && i.getSpot().getNumber().toLowerCase().contains(text)));
    }

    public void select(IncidentView incident) {
        selected = incident;
        resolution = null;
    }

    public void takeCharge(IncidentView incident) {
        try {
            service.takeCharge(incident.getId());
            selected = incident;
            FacesMessages.info("Incident pris en charge");
            refresh();
        } catch (BusinessException e) {
            FacesMessages.error(e);
        }
    }

    public void close() {
        if (selected == null) {
            return;
        }
        try {
            service.close(selected.getId(), new CloseIncidentRequest(resolution));
            resolution = null;
            FacesMessages.info("Incident clos");
            refresh();
        } catch (BusinessException e) {
            FacesMessages.error(e);
        }
    }

    public void report() {
        try {
            Long target = draft.getParkingId() != null ? draft.getParkingId() : parkingId;
            Long spotId = null;
            if (target != null && draft.getSpotNumber() != null && !draft.getSpotNumber().isBlank()) {
                spotId = spotService.findByNumber(target, draft.getSpotNumber()).map(Spot::getId)
                        .orElseThrow(() -> new BusinessException(400, "VALIDATION_ERROR",
                                "Place " + draft.getSpotNumber().trim() + " introuvable dans ce parking"));
            }
            service.report(new IncidentRequest(target, spotId, draft.getType(), draft.getDescription()));
            draft = new IncidentDraft();
            FacesMessages.info("Incident déclaré, les gestionnaires sont alertés");
            refresh();
        } catch (BusinessException e) {
            FacesMessages.error(e);
        }
    }

    private List<IncidentView> toViews(List<Incident> list) {
        Map<Long, ParkingOption> parkingById = parkings.stream()
                .collect(Collectors.toMap(ParkingOption::getId, Function.identity()));
        List<Long> userIds = new ArrayList<>();
        list.forEach(i -> {
            userIds.add(i.getReportedBy());
            userIds.add(i.getAssignedTo());
            userIds.add(i.getClosedBy());
        });
        Map<Long, UserRef> users = spotService.users(userIds);
        Map<Long, Spot> spots = spotService.spotsById(list.stream().map(Incident::getSpotId).toList());
        Map<Long, String> sensors = spotService.sensorCodes(list.stream().map(Incident::getSensorId).toList());
        return list.stream().map(i -> new IncidentView(i,
                parkingById.getOrDefault(i.getParkingId(), new ParkingOption(i.getParkingId(), "#" + i.getParkingId())),
                i.getSpotId() == null || !spots.containsKey(i.getSpotId()) ? null
                        : new Ref(i.getSpotId(), spots.get(i.getSpotId()).getNumber()),
                i.getSensorId() == null ? null : new Ref(i.getSensorId(), sensors.getOrDefault(i.getSensorId(), "#" + i.getSensorId())),
                users)).toList();
    }

    public IncidentStatus[] getStatuses() {
        return IncidentStatus.values();
    }

    public IncidentType[] getTypes() {
        return IncidentType.values();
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

    public String getStatusFilter() {
        return statusFilter;
    }

    public void setStatusFilter(String statusFilter) {
        this.statusFilter = statusFilter;
    }

    public String getTypeFilter() {
        return typeFilter;
    }

    public void setTypeFilter(String typeFilter) {
        this.typeFilter = typeFilter;
    }

    public String getSearch() {
        return search;
    }

    public void setSearch(String search) {
        this.search = search;
    }

    public List<IncidentView> getIncidents() {
        return filtered().filter(this::matchesStatus).toList();
    }

    public IncidentView getSelected() {
        return selected;
    }

    public String getResolution() {
        return resolution;
    }

    public void setResolution(String resolution) {
        this.resolution = resolution;
    }

    public IncidentDraft getDraft() {
        return draft;
    }

    /** Référence affichable : place {id, number} ou capteur {id, code}. */
    public static class Ref implements Serializable {

        private static final long serialVersionUID = 1L;

        private final long id;
        private final String label;

        Ref(long id, String label) {
            this.id = id;
            this.label = label;
        }

        public long getId() {
            return id;
        }

        public String getNumber() {
            return label;
        }

        public String getCode() {
            return label;
        }
    }

    /** Incident affiché : parking, place, capteur et personnes résolus en noms. */
    public static class IncidentView implements Serializable {

        private static final long serialVersionUID = 1L;

        private final long id;
        private final ParkingOption parking;
        private final Ref spot;
        private final Ref sensor;
        private final Long reservationId;
        private final IncidentType type;
        private final IncidentStatus status;
        private final String description;
        private final String resolution;
        private final LocalDateTime createdAt;
        private final LocalDateTime updatedAt;
        private final LocalDateTime closedAt;
        private final UserRef reportedBy;
        private final UserRef assignedTo;
        private final UserRef closedBy;

        IncidentView(Incident i, ParkingOption parking, Ref spot, Ref sensor, Map<Long, UserRef> users) {
            this.id = i.getId();
            this.parking = parking;
            this.spot = spot;
            this.sensor = sensor;
            this.reservationId = i.getReservationId();
            this.type = i.getType();
            this.status = i.getStatus();
            this.description = i.getDescription();
            this.resolution = i.getResolution();
            this.createdAt = i.getCreatedAt();
            this.updatedAt = i.getUpdatedAt();
            this.closedAt = i.getClosedAt();
            this.reportedBy = i.getReportedBy() == null ? null : users.get(i.getReportedBy());
            this.assignedTo = i.getAssignedTo() == null ? null : users.get(i.getAssignedTo());
            this.closedBy = i.getClosedBy() == null ? null : users.get(i.getClosedBy());
        }

        public long getId() {
            return id;
        }

        public ParkingOption getParking() {
            return parking;
        }

        public Ref getSpot() {
            return spot;
        }

        public Ref getSensor() {
            return sensor;
        }

        public Long getReservationId() {
            return reservationId;
        }

        public IncidentType getType() {
            return type;
        }

        public IncidentStatus getStatus() {
            return status;
        }

        public String getDescription() {
            return description;
        }

        public String getResolution() {
            return resolution;
        }

        public LocalDateTime getCreatedAt() {
            return createdAt;
        }

        public LocalDateTime getUpdatedAt() {
            return updatedAt;
        }

        public LocalDateTime getClosedAt() {
            return closedAt;
        }

        public UserRef getReportedBy() {
            return reportedBy;
        }

        public UserRef getAssignedTo() {
            return assignedTo;
        }

        public UserRef getClosedBy() {
            return closedBy;
        }
    }

    /** Formulaire de déclaration : parkingId, type, spotNumber (facultatif), description. */
    public static class IncidentDraft implements Serializable {

        private static final long serialVersionUID = 1L;

        private Long parkingId;
        private String spotNumber;
        private IncidentType type = IncidentType.OTHER;
        private String description;

        public Long getParkingId() {
            return parkingId;
        }

        public void setParkingId(Long parkingId) {
            this.parkingId = parkingId;
        }

        public String getSpotNumber() {
            return spotNumber;
        }

        public void setSpotNumber(String spotNumber) {
            this.spotNumber = spotNumber;
        }

        public IncidentType getType() {
            return type;
        }

        public void setType(IncidentType type) {
            this.type = type;
        }

        public String getDescription() {
            return description;
        }

        public void setDescription(String description) {
            this.description = description;
        }
    }
}
