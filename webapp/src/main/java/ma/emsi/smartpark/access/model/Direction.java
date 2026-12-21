package ma.emsi.smartpark.access.model;

/** Sens d'un passage. Mêmes valeurs que dans MySQL ; code : lettre écrite dans le QR. */
public enum Direction {
    ENTRY("E"),
    EXIT("S");

    private final String code;

    Direction(String code) {
        this.code = code;
    }

    public String code() {
        return code;
    }
}
