package ma.emsi.smartpark.parking.web;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import ma.emsi.smartpark.parking.service.OpeningHours;

/** Une ligne du formulaire des horaires : jour, ouvert ou non, heures "HH:mm". */
public class OpeningDay implements Serializable {

    private static final long serialVersionUID = 1L;

    private String day;
    private String label;
    private boolean open;
    private String from = "08:00";
    private String to = "20:00";

    /** Les 7 jours, remplis depuis le JSON de la base. */
    public static List<OpeningDay> fromJson(String json) {
        Map<String, List<String>> hours = OpeningHours.fromJson(json);
        List<OpeningDay> days = new ArrayList<>();
        OpeningHours.DAYS.forEach((code, label) -> {
            OpeningDay d = new OpeningDay();
            d.day = code;
            d.label = label;
            List<String> slot = hours.get(code);
            if (slot != null) {
                d.open = true;
                d.from = slot.get(0);
                d.to = slot.get(1);
            }
            days.add(d);
        });
        return days;
    }

    /** Map attendue par ParkingRequest (les jours fermés sont absents). */
    public static Map<String, List<String>> toMap(List<OpeningDay> days) {
        Map<String, List<String>> hours = new LinkedHashMap<>();
        for (OpeningDay d : days) {
            if (d.open) {
                hours.put(d.day, List.of(d.from, d.to));
            }
        }
        return hours;
    }

    public String getDay() {
        return day;
    }

    public String getLabel() {
        return label;
    }

    public boolean isOpen() {
        return open;
    }

    public void setOpen(boolean open) {
        this.open = open;
    }

    public String getFrom() {
        return from;
    }

    public void setFrom(String from) {
        this.from = from;
    }

    public String getTo() {
        return to;
    }

    public void setTo(String to) {
        this.to = to;
    }
}
