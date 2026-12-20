package ma.emsi.smartpark.common.error;

/** Format JSON unique des erreurs de l'API. */
public record ErrorResponse(String timestamp, int status, String code, String message, String path, String traceId) {
}
