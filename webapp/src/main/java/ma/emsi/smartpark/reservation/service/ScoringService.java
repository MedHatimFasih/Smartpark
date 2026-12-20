package ma.emsi.smartpark.reservation.service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.ToDoubleFunction;
import ma.emsi.smartpark.common.enums.SpotCategory;
import ma.emsi.smartpark.reservation.repository.ReservationLookups.Weights;

/**
 * Algorithme d'attribution du cahier des charges : S(p) = wd·D + wt·T + wc·C + wm·M, à minimiser.
 * D, T, M : distance, tarif, marche ramenés dans [0 ; 1] par min-max (0 si tous égaux) ; C : pénalité de catégorie.
 */
public final class ScoringService {

    private ScoringService() {
    }

    /** Une place candidate, avec son tarif et son devis pour le créneau. */
    public record Candidate(long spotId, String spotNumber, long parkingId, String parkingName, SpotCategory category,
                            double distanceMeters, BigDecimal hourlyRate, int walkingMeters,
                            long pricingRuleId, BigDecimal total) implements java.io.Serializable {
    }

    public record Scored(Candidate candidate, double score) implements java.io.Serializable {
    }

    /** 0 = catégorie demandée, 0,5 = place STANDARD pour une autre demande, null = exclue (PMR et ÉLECTRIQUE jamais pour STANDARD ou MOTO). */
    public static Double categoryPenalty(SpotCategory requested, SpotCategory spot) {
        if (spot == requested) {
            return 0.0;
        }
        return spot == SpotCategory.STANDARD ? 0.5 : null;
    }

    /** Classe les places compatibles du meilleur (plus petit score) au moins bon ; égalité : plus petit identifiant. */
    public static List<Scored> rank(List<Candidate> candidates, SpotCategory requested, Weights w) {
        List<Candidate> eligible = candidates.stream().filter(c -> categoryPenalty(requested, c.category()) != null).toList();
        ToDoubleFunction<Candidate> d = Candidate::distanceMeters;
        ToDoubleFunction<Candidate> t = c -> c.hourlyRate().doubleValue();
        ToDoubleFunction<Candidate> m = Candidate::walkingMeters;
        List<Scored> scored = new ArrayList<>();
        for (Candidate c : eligible) {
            double score = w.distance() * normalize(eligible, d, c) + w.price() * normalize(eligible, t, c)
                    + w.category() * categoryPenalty(requested, c.category()) + w.walking() * normalize(eligible, m, c);
            scored.add(new Scored(c, score));
        }
        scored.sort(Comparator.comparingDouble(Scored::score).thenComparingLong(s -> s.candidate().spotId()));
        return scored;
    }

    static double normalize(List<Candidate> all, ToDoubleFunction<Candidate> value, Candidate c) {
        double min = all.stream().mapToDouble(value).min().orElse(0);
        double max = all.stream().mapToDouble(value).max().orElse(0);
        return max == min ? 0 : (value.applyAsDouble(c) - min) / (max - min);
    }

    /** Distance à vol d'oiseau en mètres (formule de Haversine). */
    public static double haversineMeters(double lat1, double lon1, double lat2, double lon2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.pow(Math.sin(dLat / 2), 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * Math.pow(Math.sin(dLon / 2), 2);
        return 2 * 6_371_000 * Math.asin(Math.sqrt(a));
    }
}
