package ma.emsi.smartpark;

import static org.junit.jupiter.api.Assertions.assertThrows;

import java.lang.reflect.Field;
import java.util.Set;
import ma.emsi.smartpark.common.enums.RoleName;
import ma.emsi.smartpark.common.error.BusinessException;
import ma.emsi.smartpark.common.security.AccessGuard;
import ma.emsi.smartpark.contract.UserContext;
import org.junit.jupiter.api.function.Executable;

/** Utilisateur connecté d'un test, avec le vrai AccessGuard : les règles de droits sont donc testées aussi. */
public final class TestUser implements UserContext {

    public static final long ID = 1;

    private RoleName role = RoleName.ADMIN;
    private Set<Long> parkings = Set.of();

    /** Change de rôle ; parkings : ceux où l'utilisateur est affecté. */
    public void is(RoleName newRole, Long... assigned) {
        role = newRole;
        parkings = Set.of(assigned);
    }

    @Override
    public long currentUserId() {
        return ID;
    }

    @Override
    public RoleName currentRole() {
        return role;
    }

    @Override
    public Set<Long> assignedParkingIds() {
        return parkings;
    }

    /** À appeler après la création du service par @InjectMocks. */
    public void connectTo(Object service) {
        AccessGuard guard = new AccessGuard();
        set(guard, UserContext.class, this);
        set(service, AccessGuard.class, guard);
        set(service, UserContext.class, this);
    }

    /** L'identifiant est normalement donné par MySQL. */
    public static <T> T withId(T entity, long id) {
        for (Class<?> c = entity.getClass(); c != null; c = c.getSuperclass()) {
            for (Field field : c.getDeclaredFields()) {
                if (field.getName().equals("id")) {
                    write(entity, field, id);
                    return entity;
                }
            }
        }
        throw new IllegalArgumentException("Pas d'identifiant : " + entity.getClass());
    }

    /** Code de l'erreur métier attendue. */
    public static String code(Executable action) {
        return assertThrows(BusinessException.class, action).getCode();
    }

    private static void set(Object target, Class<?> type, Object value) {
        for (Field field : target.getClass().getDeclaredFields()) {
            if (field.getType() == type) {
                write(target, field, value);
            }
        }
    }

    private static void write(Object target, Field field, Object value) {
        try {
            field.setAccessible(true);
            field.set(target, value);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }
}
