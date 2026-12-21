package ma.emsi.smartpark.common.web;

import jakarta.faces.application.ViewExpiredException;
import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;

/**
 * Page d'erreur du site (error-page de web.xml). Pas une page Faces : après un formulaire expiré, elle échouerait à son
 * tour ; et sans le gabarit, qui lit la base, elle s'affiche même si MySQL est arrêté.
 */
@WebServlet("/erreur")
public class ErrorPageServlet extends HttpServlet {

    private static final long serialVersionUID = 1L;

    @Override
    protected void service(HttpServletRequest request, HttpServletResponse response) throws IOException {
        Integer status = (Integer) request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE);
        if (status == null) { // adresse ouverte directement
            status = HttpServletResponse.SC_NOT_FOUND;
            response.setStatus(status);
        }
        String title;
        String text;
        if (request.getAttribute(RequestDispatcher.ERROR_EXCEPTION) instanceof ViewExpiredException) {
            title = "Page expirée";
            text = "Votre session a expiré ou la page est restée ouverte trop longtemps. Rouvrez-la et recommencez.";
        } else if (status == HttpServletResponse.SC_NOT_FOUND) {
            title = "Page introuvable";
            text = "Cette adresse n'existe pas ou a changé.";
        } else if (status == HttpServletResponse.SC_FORBIDDEN) {
            title = "Accès refusé";
            text = "Votre compte n'a pas le droit d'ouvrir cette page.";
        } else {
            title = "Une erreur est survenue";
            text = "Réessayez dans un instant. Si le problème continue, prévenez le gestionnaire du parking.";
        }
        String root = request.getContextPath();
        response.setContentType("text/html;charset=UTF-8");
        response.getWriter().write("""
                <!DOCTYPE html>
                <html lang="fr">
                <head>
                    <meta charset="UTF-8"/>
                    <meta name="viewport" content="width=device-width, initial-scale=1"/>
                    <title>%2$s - SmartPark</title>
                    <link rel="stylesheet" href="%1$s/resources/css/app.css"/>
                </head>
                <body>
                    <header class="topbar"><a class="brand" href="%1$s/index.xhtml">SmartPark</a></header>
                    <main class="content"><h1>%2$s</h1><p>%3$s</p><p><a href="%1$s/index.xhtml">Retour à l'accueil</a></p></main>
                </body>
                </html>
                """.formatted(root, title, text));
    }
}
