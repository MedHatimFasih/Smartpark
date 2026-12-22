package ma.emsi.smartpark.common.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;

/** En-têtes de sécurité de toutes les réponses. Déclaré dans web.xml pour passer avant les autres filtres. */
public class SecurityHeadersFilter extends HttpFilter {

    private static final long serialVersionUID = 1L;

    /** 'unsafe-inline' et 'unsafe-eval' : exigés par PrimeFaces. Images externes : seulement la carte OpenStreetMap. */
    static final String CONTENT_SECURITY_POLICY = "default-src 'self'; script-src 'self' 'unsafe-inline' 'unsafe-eval'; "
            + "style-src 'self' 'unsafe-inline'; font-src 'self' data:; "
            + "img-src 'self' data: blob: https://tile.openstreetmap.org https://*.tile.openstreetmap.org; "
            + "object-src 'none'; base-uri 'self'; form-action 'self'; frame-ancestors 'self'";

    @Override
    protected void doFilter(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        response.setHeader("Content-Security-Policy", CONTENT_SECURITY_POLICY);
        response.setHeader("X-Content-Type-Options", "nosniff");
        response.setHeader("X-Frame-Options", "SAMEORIGIN");
        // Le jeton de réinitialisation est dans l'adresse : seule l'origine part vers un autre site (exigée par la carte)
        response.setHeader("Referrer-Policy", "strict-origin-when-cross-origin");
        response.setHeader("Permissions-Policy", "camera=(self), geolocation=(self), microphone=()");
        // Sans la version de Payara
        response.setHeader("Server", "SmartPark");
        response.setHeader("X-Powered-By", "SmartPark");
        // Pas sur localhost : le navigateur imposerait HTTPS à tous les autres projets de ce PC
        if (request.isSecure() && !"localhost".equalsIgnoreCase(request.getServerName())) {
            response.setHeader("Strict-Transport-Security", "max-age=31536000");
        }
        chain.doFilter(request, response);
    }
}
