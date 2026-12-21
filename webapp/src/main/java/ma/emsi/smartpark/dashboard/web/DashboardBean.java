package ma.emsi.smartpark.dashboard.web;

import jakarta.annotation.PostConstruct;
import jakarta.faces.view.ViewScoped;
import jakarta.inject.Inject;
import jakarta.inject.Named;
import jakarta.json.Json;
import jakarta.json.JsonArrayBuilder;
import jakarta.json.JsonObjectBuilder;
import java.io.ByteArrayInputStream;
import java.io.Serializable;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import ma.emsi.smartpark.common.enums.ReservationStatus;
import ma.emsi.smartpark.common.web.ParkingOption;
import ma.emsi.smartpark.common.web.ParkingOptions;
import ma.emsi.smartpark.dashboard.model.Overview;
import ma.emsi.smartpark.dashboard.model.Revenue;
import ma.emsi.smartpark.dashboard.service.DashboardService;
import org.primefaces.model.DefaultStreamedContent;
import org.primefaces.model.StreamedContent;

/** Page du tableau de bord : indicateurs, graphiques (p:chart, configuration Chart.js en JSON) et comparaison. */
@Named
@ViewScoped
public class DashboardBean implements Serializable {

    private static final long serialVersionUID = 1L;
    private static final String TEAL = "#0e7c86";
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM");
    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("MMM yyyy", Locale.FRENCH);

    /** Une barre : aussi une ligne du tableau « Voir les chiffres ». */
    public static class Bar implements Serializable {
        private static final long serialVersionUID = 1L;
        private final String label;
        private final BigDecimal value;

        Bar(String label, BigDecimal value) {
            this.label = label;
            this.value = value;
        }

        public String getLabel() { return label; }
        public BigDecimal getValue() { return value; }
    }

    /** Un graphique : une seule série, donc une seule couleur et pas de légende. */
    public static class BarChart implements Serializable {
        private static final long serialVersionUID = 1L;
        private final String title;
        private final String hint;
        private final List<Bar> bars;
        private final String json;

        BarChart(String title, String hint, boolean horizontal, List<Bar> bars) {
            this.title = title;
            this.hint = hint;
            this.bars = bars;
            this.json = config(title, horizontal, bars);
        }

        public String getTitle() { return title; }
        public String getHint() { return hint; }
        public List<Bar> getBars() { return bars; }
        public String getJson() { return json; }
        public boolean isNoData() { return bars.stream().allMatch(b -> b.value.signum() == 0); }
    }

    @Inject
    private DashboardService service;

    @Inject
    private ParkingOptions parkingOptions;

    private List<ParkingOption> parkings = List.of();
    private Long parkingId;
    private transient Overview overview;
    private List<BarChart> charts = List.of();

    @PostConstruct
    void init() {
        parkings = parkingOptions.forCurrentUser();
        load();
    }

    /** Filtre changé, ou rafraîchissement périodique. */
    public void load() {
        refresh();
        Revenue revenue = service.revenue(parkingId);
        charts = List.of(
                new BarChart("Revenus par jour (DH)", "30 derniers jours, remboursements déduits", false, revenue.daily().stream()
                        .map(p -> new Bar(DAY.format(p.date()), p.amount())).toList()),
                new BarChart("Revenus par mois (DH)", "12 derniers mois, remboursements déduits", false, revenue.monthly().stream()
                        .map(p -> new Bar(MONTH.format(p.date()), p.amount())).toList()),
                new BarChart("Réservations par statut", "Débutées depuis 30 jours ou à venir", true, overview.reservations().entrySet().stream()
                        .map(e -> new Bar(label(e.getKey()), BigDecimal.valueOf(e.getValue()))).toList()),
                new BarChart("Heures de pointe (entrées)", "Entrées des 30 derniers jours, par heure du Maroc", false,
                        service.peakHours(parkingId).stream()
                                .map(h -> new Bar(h.hour() + " h", BigDecimal.valueOf(h.entries()))).toList()));
    }

    /** Une place a changé (WebSocket) : l'occupation est relue, les statistiques viennent du cache. */
    public void refresh() {
        overview = service.overview(parkingId);
    }

    /** Export du parking choisi dans le filtre. */
    public StreamedContent getCsv() {
        byte[] content = service.csv(parkingId).getBytes(StandardCharsets.UTF_8);
        return DefaultStreamedContent.builder().name("smartpark-tableau-de-bord-" + LocalDate.now() + ".csv")
                .contentType("text/csv; charset=UTF-8").stream(() -> new ByteArrayInputStream(content)).build();
    }

    static String config(String title, boolean horizontal, List<Bar> bars) {
        JsonArrayBuilder labels = Json.createArrayBuilder();
        JsonArrayBuilder values = Json.createArrayBuilder();
        bars.forEach(b -> {
            labels.add(b.label);
            values.add(b.value);
        });
        JsonObjectBuilder valueAxis = Json.createObjectBuilder().add("beginAtZero", true)
                .add("ticks", Json.createObjectBuilder().add("precision", 0).add("maxTicksLimit", 6))
                .add("grid", Json.createObjectBuilder().add("color", "#e8eef4"))
                .add("border", Json.createObjectBuilder().add("display", false));
        JsonObjectBuilder labelAxis = Json.createObjectBuilder()
                .add("grid", Json.createObjectBuilder().add("display", false))
                .add("ticks", Json.createObjectBuilder().add("maxRotation", 0).add("autoSkipPadding", 12));
        return Json.createObjectBuilder()
                .add("type", "bar")
                .add("data", Json.createObjectBuilder().add("labels", labels)
                        .add("datasets", Json.createArrayBuilder().add(Json.createObjectBuilder()
                                .add("label", title).add("data", values).add("backgroundColor", TEAL)
                                .add("borderRadius", 4).add("maxBarThickness", 24))))
                .add("options", Json.createObjectBuilder()
                        .add("indexAxis", horizontal ? "y" : "x")
                        .add("locale", "fr-FR").add("responsive", true).add("maintainAspectRatio", false).add("animation", false)
                        // La bulle s'ouvre en passant dans la colonne, pas seulement sur la barre
                        .add("interaction", Json.createObjectBuilder().add("mode", "index").add("intersect", false)
                                .add("axis", horizontal ? "y" : "x"))
                        .add("plugins", Json.createObjectBuilder().add("legend", Json.createObjectBuilder().add("display", false)))
                        .add("scales", Json.createObjectBuilder().add(horizontal ? "x" : "y", valueAxis)
                                .add(horizontal ? "y" : "x", labelAxis)))
                .build().toString();
    }

    private static String label(ReservationStatus status) {
        return switch (status) {
            case CONFIRMEE -> "Confirmées";
            case EN_COURS -> "En cours";
            case TERMINEE -> "Terminées";
            case ANNULEE -> "Annulées";
            case EXPIREE -> "Expirées";
        };
    }

    public String duration(Long minutes) {
        return minutes == null ? "–" : minutes < 60 ? minutes + " min" : minutes / 60 + " h " + minutes % 60 + " min";
    }

    /** Parkings à suivre en direct, pour m10.js. */
    public String getParkingIds() {
        return parkings.stream().map(p -> String.valueOf(p.getId())).collect(Collectors.joining(","));
    }

    public Overview getOverview() {
        if (overview == null) {
            refresh();
        }
        return overview;
    }

    public List<BarChart> getCharts() {
        return charts;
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
}
