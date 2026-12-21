package ma.emsi.smartpark.auth.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.security.enterprise.credential.Credential;
import jakarta.security.enterprise.credential.UsernamePasswordCredential;
import jakarta.security.enterprise.identitystore.CredentialValidationResult;
import jakarta.security.enterprise.identitystore.IdentityStore;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Set;
import ma.emsi.smartpark.common.error.BusinessException;

/** Connexion par e-mail et mot de passe. Les règles sont dans LoginService. */
@ApplicationScoped
public class DatabaseIdentityStore implements IdentityStore {

    @Inject
    private LoginService loginService;

    @Inject
    private HttpServletRequest request;

    @Override
    public CredentialValidationResult validate(Credential credential) {
        if (!(credential instanceof UsernamePasswordCredential login)) {
            return CredentialValidationResult.NOT_VALIDATED_RESULT;
        }
        try {
            return loginService.login(login.getCaller(), login.getPasswordAsString(),
                            request.getRemoteAddr(), request.getHeader("User-Agent"))
                    .map(user -> new CredentialValidationResult(user.getEmail(), Set.of(user.getRole().getName().name())))
                    .orElse(CredentialValidationResult.INVALID_RESULT);
        } catch (BusinessException tooManyAttempts) {
            return CredentialValidationResult.INVALID_RESULT; // login-error.xhtml explique le blocage
        }
    }
}
