package ma.emsi.smartpark.reservation.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.List;
import ma.emsi.smartpark.common.enums.SpotCategory;
import ma.emsi.smartpark.reservation.repository.ReservationLookups.Weights;
import ma.emsi.smartpark.reservation.service.ScoringService.Candidate;
import ma.emsi.smartpark.reservation.service.ScoringService.Scored;
import org.junit.jupiter.api.Test;

class ScoringServiceTest {

    private static final Weights BALANCED = new Weights("Équilibré", 0.35, 0.30, 0.15, 0.20);
    private static final Weights CHEAP = new Weights("Économique", 0.15, 0.55, 0.15, 0.15);

    private static Candidate spot(long id, SpotCategory category, double distance, String rate, int walking) {
        return new Candidate(id, "N" + id, 1, "P", category, distance, new BigDecimal(rate), walking, 7, new BigDecimal("10"));
    }

    private static List<Long> ids(List<Scored> ranked) {
        return ranked.stream().map(s -> s.candidate().spotId()).toList();
    }

    @Test
    void categoryPenaltyFollowsTheSpecification() {
        assertEquals(0.0, ScoringService.categoryPenalty(SpotCategory.PMR, SpotCategory.PMR));
        assertEquals(0.5, ScoringService.categoryPenalty(SpotCategory.MOTO, SpotCategory.STANDARD));
        assertEquals(0.5, ScoringService.categoryPenalty(SpotCategory.ELECTRIQUE, SpotCategory.STANDARD));
        assertNull(ScoringService.categoryPenalty(SpotCategory.STANDARD, SpotCategory.PMR));
        assertNull(ScoringService.categoryPenalty(SpotCategory.STANDARD, SpotCategory.ELECTRIQUE));
        assertNull(ScoringService.categoryPenalty(SpotCategory.MOTO, SpotCategory.PMR));
        assertNull(ScoringService.categoryPenalty(SpotCategory.STANDARD, SpotCategory.MOTO));
    }

    @Test
    void reservedCategoriesAreNeverProposedToStandardRequests() {
        List<Scored> ranked = ScoringService.rank(List.of(
                spot(1, SpotCategory.PMR, 0, "5", 0),
                spot(2, SpotCategory.ELECTRIQUE, 0, "5", 0),
                spot(3, SpotCategory.STANDARD, 900, "9", 80)), SpotCategory.STANDARD, BALANCED);
        assertEquals(List.of(3L), ids(ranked));
    }

    @Test
    void equalValuesNormalizeToZeroAndTiesGoToSmallestId() {
        List<Scored> ranked = ScoringService.rank(List.of(
                spot(9, SpotCategory.STANDARD, 100, "5", 10),
                spot(4, SpotCategory.STANDARD, 100, "5", 10)), SpotCategory.STANDARD, BALANCED);
        assertEquals(List.of(4L, 9L), ids(ranked));
        assertEquals(0.0, ranked.get(0).score());
    }

    @Test
    void computesTheWeightedMinMaxScore() {
        // D : 0 / 1 ; T : 1 / 0 ; M : 0,5 / 0 (marche 50 entre 0 et 100)
        List<Scored> ranked = ScoringService.rank(List.of(
                spot(1, SpotCategory.STANDARD, 100, "10", 50),
                spot(2, SpotCategory.STANDARD, 500, "6", 0),
                spot(3, SpotCategory.STANDARD, 300, "8", 100)), SpotCategory.STANDARD, BALANCED);
        Scored first = ranked.stream().filter(s -> s.candidate().spotId() == 1).findFirst().orElseThrow();
        assertEquals(0.35 * 0 + 0.30 * 1 + 0.20 * 0.5, first.score(), 1e-9);
        Scored second = ranked.stream().filter(s -> s.candidate().spotId() == 2).findFirst().orElseThrow();
        assertEquals(0.35 * 1 + 0.30 * 0 + 0.20 * 0, second.score(), 1e-9);
        assertEquals(List.of(2L, 1L, 3L), ids(ranked));
    }

    @Test
    void profileChangesTheWinner() {
        List<Candidate> spots = List.of(
                spot(1, SpotCategory.STANDARD, 50, "12", 10),   // proche mais cher
                spot(2, SpotCategory.STANDARD, 800, "4", 10));  // loin mais bon marché
        Weights near = new Weights("Proche", 0.55, 0.15, 0.15, 0.15);
        assertEquals(1L, ids(ScoringService.rank(spots, SpotCategory.STANDARD, near)).get(0));
        assertEquals(2L, ids(ScoringService.rank(spots, SpotCategory.STANDARD, CHEAP)).get(0));
    }

    @Test
    void sameCategoryBeatsStandardFallback() {
        List<Scored> ranked = ScoringService.rank(List.of(
                spot(1, SpotCategory.STANDARD, 100, "5", 10),
                spot(2, SpotCategory.ELECTRIQUE, 100, "5", 10)), SpotCategory.ELECTRIQUE, BALANCED);
        assertEquals(List.of(2L, 1L), ids(ranked));
        assertEquals(0.15 * 0.5, ranked.get(1).score(), 1e-9);
    }

    @Test
    void haversineIsAboutOneKilometrePerHundredthOfLatitude() {
        double d = ScoringService.haversineMeters(31.62, -8.0, 31.63, -8.0);
        assertTrue(d > 1100 && d < 1125, "distance " + d);
    }
}
