package ma.emsi.smartpark.common.validation;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import java.util.Comparator;
import java.util.Set;
import java.util.stream.Collectors;
import ma.emsi.smartpark.common.error.BusinessException;

/**
 * Applique Bean Validation aux DTO d'entrée dans les services.
 * Les pages Faces et l'API passent ainsi par la même validation.
 */
@ApplicationScoped
public class RequestValidator {

    @Inject
    private Validator validator;

    /** 400 VALIDATION_ERROR avec la liste des champs invalides. */
    public <T> T validate(T request) {
        if (request == null) {
            throw new BusinessException(400, "VALIDATION_ERROR", "Données manquantes");
        }
        Set<ConstraintViolation<T>> violations = validator.validate(request);
        if (!violations.isEmpty()) {
            String message = violations.stream()
                    .sorted(Comparator.comparing(v -> v.getPropertyPath().toString()))
                    .map(v -> v.getPropertyPath() + " : " + v.getMessage())
                    .collect(Collectors.joining(" ; "));
            throw new BusinessException(400, "VALIDATION_ERROR", message);
        }
        return request;
    }
}
