package ma.emsi.smartpark.common.error;

/** Erreur métier avec un code HTTP et un code lisible, par exemple 409 et SPOT_TAKEN. */
public class BusinessException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final int httpStatus;
    private final String code;

    public BusinessException(int httpStatus, String code, String message) {
        super(message);
        this.httpStatus = httpStatus;
        this.code = code;
    }

    public static BusinessException notFound(String message) {
        return new BusinessException(404, "NOT_FOUND", message);
    }

    public static BusinessException conflict(String code, String message) {
        return new BusinessException(409, code, message);
    }

    public int getHttpStatus() {
        return httpStatus;
    }

    public String getCode() {
        return code;
    }
}
