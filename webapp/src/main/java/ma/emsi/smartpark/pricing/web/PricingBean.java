package ma.emsi.smartpark.pricing.web;

import jakarta.annotation.PostConstruct;
import jakarta.faces.view.ViewScoped;
import jakarta.inject.Inject;
import jakarta.inject.Named;
import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import ma.emsi.smartpark.common.api.UserRef;
import ma.emsi.smartpark.common.enums.SpotCategory;
import ma.emsi.smartpark.common.error.BusinessException;
import ma.emsi.smartpark.common.persistence.EntityManagers;
import ma.emsi.smartpark.common.web.FacesMessages;
import ma.emsi.smartpark.common.web.ParkingOption;
import ma.emsi.smartpark.common.web.ParkingOptions;
import ma.emsi.smartpark.pricing.model.Holiday;
import ma.emsi.smartpark.pricing.model.PricingRule;
import ma.emsi.smartpark.pricing.service.PriceCalculator;
import ma.emsi.smartpark.pricing.service.PricingAdminService;
import ma.emsi.smartpark.pricing.service.dto.HolidayRequest;

/** Contrôleur de manager/pricing.xhtml : versions des règles, simulateur de prix, jours fériés. */
@Named
@ViewScoped
public class PricingBean implements Serializable {

    private static final long serialVersionUID = 1L;

    @Inject
    private PricingAdminService admin;

    @Inject
    private ParkingOptions parkingOptions;

    private List<ParkingOption> parkings = List.of();
    /** null = règle globale. */
    private Long scopeParkingId;
    private RuleForm current;
    private List<RuleForm> versions = List.of();
    private RuleForm selected;
    private RuleForm draft;
    private List<Holiday> holidays = List.of();
    private HolidayForm holiday = new HolidayForm();
    private SpotCategory simCategory = SpotCategory.STANDARD;
    private LocalDateTime simStart;
    private LocalDateTime simEnd;
    private int simOccupancy = 60;
    private boolean simSubscriber;
    private Simulation simulation;

    @PostConstruct
    public void init() {
        try {
            parkings = parkingOptions.forCurrentUser();
        } catch (BusinessException e) {
            FacesMessages.error(e);
        }
        LocalDateTime start = EntityManagers.nowUtc().plusDays(1).withHour(17).withMinute(30).withSecond(0).withNano(0);
        simStart = start;
        simEnd = start.plusHours(3);
        changeScope();
        loadHolidays();
    }

    public void changeScope() {
        selected = null;
        simulation = null;
        try {
            List<PricingRule> list = admin.versions(scopeParkingId);
            Map<Long, UserRef> users =
                    admin.users(list.stream().map(PricingRule::getCreatedBy).toList());
            versions = list.stream().map(r -> RuleForm.of(r, users.get(r.getCreatedBy()))).toList();
            current = admin.current(scopeParkingId)
                    .flatMap(c -> versions.stream().filter(v -> v.getId().equals(c.getId())).findFirst())
                    .orElse(null);
        } catch (BusinessException e) {
            versions = List.of();
            current = null;
            FacesMessages.error(e);
        }
    }

    public void view(RuleForm version) {
        selected = version;
    }

    /** Brouillon : copie de la version en vigueur (ou des valeurs par défaut), à partir de demain 00:00. */
    public void newVersion() {
        LocalDateTime tomorrow = EntityManagers.nowUtc().toLocalDate().plusDays(1).atStartOfDay();
        RuleForm base = current != null ? current : (versions.isEmpty() ? RuleForm.of(new PricingRule(), null) : versions.get(0));
        draft = base.asDraft(tomorrow);
    }

    public void saveVersion() {
        if (draft == null) {
            return;
        }
        try {
            PricingRule rule = admin.createVersion(scopeParkingId, draft.toRequest());
            FacesMessages.info("Version " + rule.getVersion() + " enregistrée. Les réservations confirmées gardent leur prix.");
            draft = null;
            changeScope();
        } catch (BusinessException e) {
            FacesMessages.error(e);
        }
    }

    public void simulate() {
        try {
            PriceCalculator.Breakdown b = admin.simulate(scopeParkingId, simCategory, simStart, simEnd, simOccupancy, simSubscriber);
            simulation = new Simulation(b);
        } catch (BusinessException e) {
            simulation = null;
            FacesMessages.error(e);
        }
    }

    public void addHoliday() {
        try {
            admin.addHoliday(new HolidayRequest(holiday.getDay(), holiday.getLabel()));
            FacesMessages.info("Jour férié ajouté");
            holiday = new HolidayForm();
            loadHolidays();
        } catch (BusinessException e) {
            FacesMessages.error(e);
        }
    }

    public void deleteHoliday(Holiday h) {
        try {
            admin.deleteHoliday(h.getId());
            FacesMessages.info("Jour férié supprimé");
            loadHolidays();
        } catch (BusinessException e) {
            FacesMessages.error(e);
        }
    }

    private void loadHolidays() {
        try {
            holidays = admin.holidays(LocalDate.now().withDayOfYear(1));
        } catch (BusinessException e) {
            holidays = List.of();
        }
    }

    /** Heure de référence (UTC) pour distinguer versions passées, en vigueur et futures. */
    public LocalDateTime getNow() {
        return EntityManagers.nowUtc();
    }

    public List<ParkingOption> getParkings() {
        return parkings;
    }

    public Long getScopeParkingId() {
        return scopeParkingId;
    }

    public void setScopeParkingId(Long scopeParkingId) {
        this.scopeParkingId = scopeParkingId;
    }

    public RuleForm getCurrent() {
        return current;
    }

    public List<RuleForm> getVersions() {
        return versions;
    }

    public RuleForm getSelected() {
        return selected;
    }

    public RuleForm getDraft() {
        return draft;
    }

    public List<Holiday> getHolidays() {
        return holidays;
    }

    public HolidayForm getHoliday() {
        return holiday;
    }

    public SpotCategory getSimCategory() {
        return simCategory;
    }

    public void setSimCategory(SpotCategory simCategory) {
        this.simCategory = simCategory;
    }

    public LocalDateTime getSimStart() {
        return simStart;
    }

    public void setSimStart(LocalDateTime simStart) {
        this.simStart = simStart;
    }

    public LocalDateTime getSimEnd() {
        return simEnd;
    }

    public void setSimEnd(LocalDateTime simEnd) {
        this.simEnd = simEnd;
    }

    public int getSimOccupancy() {
        return simOccupancy;
    }

    public void setSimOccupancy(int simOccupancy) {
        this.simOccupancy = simOccupancy;
    }

    public boolean isSimSubscriber() {
        return simSubscriber;
    }

    public void setSimSubscriber(boolean simSubscriber) {
        this.simSubscriber = simSubscriber;
    }

    public Simulation getSimulation() {
        return simulation;
    }

    /** Formulaire de jour férié. */
    public static class HolidayForm implements Serializable {

        private static final long serialVersionUID = 1L;

        private LocalDate day;
        private String label;

        public LocalDate getDay() {
            return day;
        }

        public void setDay(LocalDate day) {
            this.day = day;
        }

        public String getLabel() {
            return label;
        }

        public void setLabel(String label) {
            this.label = label;
        }
    }

    /** Résultat du simulateur (classe à getters pour l'EL). */
    public static class Simulation implements Serializable {

        private static final long serialVersionUID = 1L;

        private final BigDecimal baseRate;
        private final BigDecimal hours;
        private final BigDecimal occupancyFactor;
        private final BigDecimal hourFactor;
        private final BigDecimal dayFactor;
        private final BigDecimal discountRate;
        private final BigDecimal hourlyRate;
        private final BigDecimal total;

        Simulation(PriceCalculator.Breakdown b) {
            this.baseRate = b.baseRate();
            this.hours = b.hours();
            this.occupancyFactor = b.occupancyFactor();
            this.hourFactor = b.hourFactor();
            this.dayFactor = b.dayFactor();
            this.discountRate = b.discountRate();
            this.hourlyRate = b.hourlyRate();
            this.total = b.total();
        }

        public BigDecimal getBaseRate() {
            return baseRate;
        }

        public BigDecimal getHours() {
            return hours;
        }

        public BigDecimal getOccupancyFactor() {
            return occupancyFactor;
        }

        public BigDecimal getHourFactor() {
            return hourFactor;
        }

        public BigDecimal getDayFactor() {
            return dayFactor;
        }

        public BigDecimal getDiscountRate() {
            return discountRate;
        }

        public BigDecimal getHourlyRate() {
            return hourlyRate;
        }

        public BigDecimal getTotal() {
            return total;
        }
    }
}
