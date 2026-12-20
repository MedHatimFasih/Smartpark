package ma.emsi.smartpark.reservation.web;

import jakarta.faces.application.FacesMessage;
import jakarta.faces.context.FacesContext;
import jakarta.faces.view.ViewScoped;
import jakarta.inject.Inject;
import jakarta.inject.Named;
import jakarta.json.Json;
import jakarta.json.JsonArrayBuilder;
import java.io.Serializable;
import java.util.List;
import ma.emsi.smartpark.common.enums.SpotCategory;
import ma.emsi.smartpark.common.error.BusinessException;
import ma.emsi.smartpark.notification.driver.service.FavoriteParkingService;
import ma.emsi.smartpark.reservation.service.ReservationService;
import ma.emsi.smartpark.reservation.service.ScoringService;

/** Page driver/search.xhtml : carte Leaflet, position du navigateur, liste et filtres. Les parkings viennent de M2. */
@Named
@ViewScoped
public class SearchBean implements Serializable {

    private static final long serialVersionUID = 1L;

    /** Un parking trouvé (classe et non record : Jakarta EL 5 ne lit pas les records). */
    public static class ParkingRow implements Serializable {
        private static final long serialVersionUID = 1L;
        private final long id;
        private final String name;
        private final String address;
        private final int freeSpots;
        private final long distanceMeters;
        private final double latitude;
        private final double longitude;

        ParkingRow(long id, String name, String address, int freeSpots, long distanceMeters, double latitude, double longitude) {
            this.id = id;
            this.name = name;
            this.address = address;
            this.freeSpots = freeSpots;
            this.distanceMeters = distanceMeters;
            this.latitude = latitude;
            this.longitude = longitude;
        }

        public long getId() { return id; }
        public String getName() { return name; }
        public String getAddress() { return address; }
        public int getFreeSpots() { return freeSpots; }
        public long getDistanceMeters() { return distanceMeters; }
    }

    @Inject
    private ReservationService service;

    @Inject
    private FavoriteParkingService favorites;

    private Double latitude;
    private Double longitude;
    private Integer radius = 2000;
    private SpotCategory category;
    private boolean onlyAvailable = true;
    private String name;
    private List<ParkingRow> results;

    public String search() {
        if (latitude == null || longitude == null) {
            error("Cliquez sur « Me localiser » et autorisez la position dans le navigateur.");
            return null;
        }
        try {
            results = service.searchParkings(latitude, longitude, radius, category, onlyAvailable, name).stream()
                    .map(p -> new ParkingRow(p.id(), p.name(), p.address(), p.freeSpots(),
                            Math.round(ScoringService.haversineMeters(latitude, longitude, p.latitude(), p.longitude())),
                            p.latitude(), p.longitude()))
                    .toList();
        } catch (BusinessException e) {
            results = null;
            error(e.getMessage());
        }
        return null;
    }

    /** Parkings pour la carte, en JSON (échappé par la page). */
    public String getResultsJson() {
        JsonArrayBuilder array = Json.createArrayBuilder();
        if (results != null) {
            for (ParkingRow p : results) {
                array.add(Json.createObjectBuilder().add("id", p.id).add("name", p.name).add("free", p.freeSpots)
                        .add("lat", p.latitude).add("lon", p.longitude));
            }
        }
        return array.build().toString();
    }

    /** Ajoute le parking aux favoris (alerte quand une place s'y libère, M9). */
    public String addFavorite(long parkingId) {
        FacesContext faces = FacesContext.getCurrentInstance();
        try {
            favorites.add(parkingId);
            faces.addMessage(null, new FacesMessage("Parking ajouté aux favoris."));
        } catch (BusinessException e) {
            error(e.getMessage());
        }
        return null;
    }

    public SpotCategory[] getCategories() {
        return SpotCategory.values();
    }

    private static void error(String message) {
        FacesContext.getCurrentInstance().addMessage(null, new FacesMessage(FacesMessage.SEVERITY_ERROR, message, null));
    }

    public Double getLatitude() { return latitude; }
    public void setLatitude(Double latitude) { this.latitude = latitude; }
    public Double getLongitude() { return longitude; }
    public void setLongitude(Double longitude) { this.longitude = longitude; }
    public Integer getRadius() { return radius; }
    public void setRadius(Integer radius) { this.radius = radius; }
    public SpotCategory getCategory() { return category; }
    public void setCategory(SpotCategory category) { this.category = category; }
    public boolean isOnlyAvailable() { return onlyAvailable; }
    public void setOnlyAvailable(boolean onlyAvailable) { this.onlyAvailable = onlyAvailable; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public List<ParkingRow> getResults() { return results; }
}
