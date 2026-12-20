package ma.emsi.smartpark.auth.service;

/** Réponse de connexion de l'API. expiresIn est en secondes. */
public record Tokens(String accessToken, String tokenType, long expiresIn, String refreshToken) {
}
