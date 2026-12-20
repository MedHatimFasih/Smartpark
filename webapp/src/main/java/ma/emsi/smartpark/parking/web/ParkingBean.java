package ma.emsi.smartpark.parking.web;

import jakarta.annotation.PostConstruct;
import jakarta.faces.view.ViewScoped;
import jakarta.inject.Inject;
import jakarta.inject.Named;
import java.io.Serializable;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import ma.emsi.smartpark.common.error.BusinessException;
import ma.emsi.smartpark.common.web.FacesMessages;
import ma.emsi.smartpark.parking.model.Parking;
import ma.emsi.smartpark.parking.service.ParkingService;
import ma.emsi.smartpark.parking.service.dto.ParkingRequest;

/** Contrôleur de manager/parkings.xhtml : liste, carte, création et modification des parkings. */
@Named
@ViewScoped
public class ParkingBean implements Serializable {

    private static final long serialVersionUID = 1L;
    private static final int MAX_ROWS = 500;

    @Inject
    private ParkingService parkingService;

    private List<Parking> parkings = List.of();
    private final Map<Long, CapacityView> capacities = new HashMap<>();
    private String search;
    /** "" = tous, ACTIVE, INACTIVE. */
    private String statusFilter = "";
    private ParkingForm editing;
    private List<OpeningDay> openingDays = List.of();

    @PostConstruct
    public void init() {
        refresh();
    }

    public void refresh() {
        try {
            parkings = parkingService.list(null, ParkingService.StatusFilter.ALL, 0, MAX_ROWS);
            capacities.clear();
        } catch (BusinessException e) {
            parkings = List.of();
            FacesMessages.error(e);
        }
    }

    public void newParking() {
        editing = new ParkingForm();
        openingDays = OpeningDay.fromJson(null);
    }

    public void edit(Parking parking) {
        editing = ParkingForm.of(parking);
        openingDays = OpeningDay.fromJson(parking.getOpeningHours());
    }

    public void save() {
        if (editing == null) {
            return;
        }
        ParkingRequest request = new ParkingRequest(editing.getName(), editing.getAddress(), editing.getLatitude(),
                editing.getLongitude(), OpeningDay.toMap(openingDays), editing.getVersion());
        try {
            if (editing.getId() == null) {
                parkingService.create(request);
                FacesMessages.info("Parking créé avec une zone A. Il reste inactif tant qu'il n'a aucune place.");
            } else {
                Parking saved = parkingService.update(editing.getId(), request);
                if (saved.isActive() != editing.isActive()) {
                    parkingService.setActive(saved.getId(), editing.isActive());
                }
                FacesMessages.info("Parking enregistré");
            }
            editing = null;
            refresh();
        } catch (BusinessException e) {
            FacesMessages.error(e);
        }
    }

    public void cancel() {
        editing = null;
    }

    public void toggleActive(Parking parking) {
        try {
            parkingService.setActive(parking.getId(), !parking.isActive());
            FacesMessages.info(parking.isActive() ? "Parking désactivé" : "Parking activé");
            refresh();
        } catch (BusinessException e) {
            FacesMessages.error(e);
        }
    }

    public void delete(Parking parking) {
        try {
            parkingService.delete(parking.getId());
            FacesMessages.info("Parking supprimé");
            refresh();
        } catch (BusinessException e) {
            FacesMessages.error(e);
        }
    }

    public CapacityView capacityOf(Parking parking) {
        return capacities.computeIfAbsent(parking.getId(), id -> new CapacityView(parkingService.capacity(id)));
    }

    /** Points de la carte Leaflet : [{id, name, address, lat, lng, active, free, capacity}]. */
    public String getMapPointsJson() {
        StringBuilder json = new StringBuilder("[");
        for (Parking p : parkings) {
            CapacityView c = capacityOf(p);
            if (json.length() > 1) {
                json.append(',');
            }
            json.append(String.format(Locale.ROOT,
                    "{\"id\":%d,\"name\":\"%s\",\"address\":\"%s\",\"lat\":%s,\"lng\":%s,\"active\":%b,\"free\":%d,\"capacity\":%d}",
                    p.getId(), escape(p.getName()), escape(p.getAddress()), p.getLatitude().toPlainString(),
                    p.getLongitude().toPlainString(), p.isActive(), c.getFreeSpots(), c.getCapacity()));
        }
        return json.append(']').toString();
    }

    public int getTotalParkings() {
        return parkings.size();
    }

    public long getActiveParkings() {
        return parkings.stream().filter(Parking::isActive).count();
    }

    public int getTotalCapacity() {
        return parkings.stream().mapToInt(p -> capacityOf(p).getCapacity()).sum();
    }

    public int getTotalFree() {
        return parkings.stream().mapToInt(p -> capacityOf(p).getFreeSpots()).sum();
    }

    private ParkingService.StatusFilter filter() {
        if ("ACTIVE".equals(statusFilter)) {
            return ParkingService.StatusFilter.ACTIVE;
        }
        if ("INACTIVE".equals(statusFilter)) {
            return ParkingService.StatusFilter.INACTIVE;
        }
        return ParkingService.StatusFilter.ALL;
    }

    /** Échappement JSON et HTML minimal : le texte est injecté dans un script de la page. */
    private static String escape(String text) {
        if (text == null) {
            return "";
        }
        return text.replace("\\", "\\\\").replace("\"", "\\\"").replace("<", "\\u003c").replace(">", "\\u003e")
                .replace("\n", " ").replace("\r", " ");
    }

    /** Liste filtrée à la volée : les filtres de la page sont envoyés en Ajax, sans action. */
    public List<Parking> getParkings() {
        String text = search == null ? "" : search.trim().toLowerCase();
        ParkingService.StatusFilter status = filter();
        return parkings.stream()
                .filter(p -> text.isEmpty() || p.getName().toLowerCase().contains(text)
                        || p.getAddress().toLowerCase().contains(text))
                .filter(p -> status == ParkingService.StatusFilter.ALL
                        || (status == ParkingService.StatusFilter.ACTIVE) == p.isActive())
                .toList();
    }

    public String getSearch() {
        return search;
    }

    public void setSearch(String search) {
        this.search = search;
    }

    public String getStatusFilter() {
        return statusFilter;
    }

    public void setStatusFilter(String statusFilter) {
        this.statusFilter = statusFilter;
    }

    public ParkingForm getEditing() {
        return editing;
    }

    public List<OpeningDay> getOpeningDays() {
        return openingDays;
    }

    /** Formulaire de création ou de modification (mêmes noms de propriétés que l'entité). */
    public static class ParkingForm implements Serializable {

        private static final long serialVersionUID = 1L;

        private Long id;
        private String name;
        private String address;
        private BigDecimal latitude;
        private BigDecimal longitude;
        private Integer version;
        private boolean active;

        static ParkingForm of(Parking p) {
            ParkingForm f = new ParkingForm();
            f.id = p.getId();
            f.name = p.getName();
            f.address = p.getAddress();
            f.latitude = p.getLatitude();
            f.longitude = p.getLongitude();
            f.version = p.getVersion();
            f.active = p.isActive();
            return f;
        }

        public Long getId() {
            return id;
        }

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }

        public String getAddress() {
            return address;
        }

        public void setAddress(String address) {
            this.address = address;
        }

        public BigDecimal getLatitude() {
            return latitude;
        }

        public void setLatitude(BigDecimal latitude) {
            this.latitude = latitude;
        }

        public BigDecimal getLongitude() {
            return longitude;
        }

        public void setLongitude(BigDecimal longitude) {
            this.longitude = longitude;
        }

        public Integer getVersion() {
            return version;
        }

        public boolean isActive() {
            return active;
        }

        public void setActive(boolean active) {
            this.active = active;
        }
    }
}
