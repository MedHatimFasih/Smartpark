package ma.emsi.smartpark.auth.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.annotation.WebFilter;
import jakarta.servlet.http.HttpFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;

/**
 * login.xhtml ouverte directement (favori) ou session expirée pendant la saisie : le serveur ne sait pas où revenir
 * après la connexion (404 ou page vide). On passe par une page protégée, qui affiche la connexion normalement.
 * L'affichage normal est un forward : il ne passe pas par ce filtre.
 */
@WebFilter({"/login.xhtml", "/j_security_check"})
public class DirectLoginFilter extends HttpFilter {

    private static final long serialVersionUID = 1L;

    @Override
    protected void doFilter(HttpServletRequest request, HttpServletResponse response, FilterChain chain) throws IOException {
        response.sendRedirect(request.getContextPath() + "/profile.xhtml");
    }
}
