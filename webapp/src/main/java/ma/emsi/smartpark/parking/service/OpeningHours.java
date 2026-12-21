package ma.emsi.smartpark.parking.service;

import jakarta.json.Json;
import jakarta.json.JsonArray;
import jakarta.json.JsonObject;
import jakarta.json.JsonReader;
import jakarta.json.JsonString;
import jakarta.json.JsonValue;
import java.io.StringReader;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import ma.emsi.smartpark.common.error.BusinessException;

/** Horaires d'ouverture : validation et conversion Map ↔ JSON de la colonne parking.opening_hours. */
public final class OpeningHours {

    /** Jours dans l'ordre de la semaine, avec leur libellé. */
    public static final Map<String, String> DAYS = days();

    private OpeningHours() {
    }

    /** Valide puis écrit le JSON. null ou vide = horaires non renseignés (null en base). */
    public static String toJson(Map<String, List<String>> hours) {
        if (hours == null || hours.isEmpty()) {
            return null;
        }
        StringBuilder json = new StringBuilder("{");
        for (String day : DAYS.keySet()) {
            List<String> slot = hours.get(day);
            if (slot == null || slot.isEmpty()) {
                continue;
            }
            if (slot.size() != 2) {
                throw invalid(day + " : il faut une heure d'ouverture et une heure de fermeture");
            }
            LocalTime open = time(day, slot.get(0));
            LocalTime close = time(day, slot.get(1));
            if (!open.isBefore(close)) {
                throw invalid(day + " : l'ouverture doit précéder la fermeture");
            }
            if (json.length() > 1) {
                json.append(',');
            }
            json.append('"').append(day).append("\":[\"").append(open).append("\",\"").append(close).append("\"]");
        }
        for (String day : hours.keySet()) {
            if (!DAYS.containsKey(day)) {
                throw invalid("jour inconnu " + day + " (MON, TUE, WED, THU, FRI, SAT, SUN)");
            }
        }
        return json.length() == 1 ? null : json.append('}').toString();
    }

    /** Lit le JSON de la base. Jour fermé = absent de la map. */
    public static Map<String, List<String>> fromJson(String json) {
        Map<String, List<String>> hours = new LinkedHashMap<>();
        if (json == null || json.isBlank()) {
            return hours;
        }
        try (JsonReader reader = Json.createReader(new StringReader(json))) {
            JsonObject object = reader.readObject();
            for (String day : DAYS.keySet()) {
                JsonValue value = object.get(day);
                if (value instanceof JsonArray array && array.size() == 2) {
                    hours.put(day, List.of(((JsonString) array.get(0)).getString(), ((JsonString) array.get(1)).getString()));
                }
            }
        }
        return hours;
    }

    private static LocalTime time(String day, String value) {
        try {
            return LocalTime.parse(value);
        } catch (DateTimeParseException | NullPointerException e) {
            throw invalid(day + " : heure invalide « " + value + " » (format HH:mm)");
        }
    }

    private static BusinessException invalid(String message) {
        return new BusinessException(400, "VALIDATION_ERROR", "Horaires d'ouverture : " + message);
    }

    private static Map<String, String> days() {
        Map<String, String> days = new LinkedHashMap<>();
        days.put("MON", "Lundi");
        days.put("TUE", "Mardi");
        days.put("WED", "Mercredi");
        days.put("THU", "Jeudi");
        days.put("FRI", "Vendredi");
        days.put("SAT", "Samedi");
        days.put("SUN", "Dimanche");
        return days;
    }
}
