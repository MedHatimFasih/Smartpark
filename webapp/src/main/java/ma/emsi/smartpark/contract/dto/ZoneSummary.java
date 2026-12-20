package ma.emsi.smartpark.contract.dto;

/** Zone vue par les autres modules. */
public record ZoneSummary(long id, long parkingId, String code, String label, int floor) {
}
