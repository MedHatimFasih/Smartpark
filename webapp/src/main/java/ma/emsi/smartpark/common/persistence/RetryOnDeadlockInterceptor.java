package ma.emsi.smartpark.common.persistence;

import jakarta.annotation.Priority;
import jakarta.interceptor.AroundInvoke;
import jakarta.interceptor.Interceptor;
import jakarta.interceptor.InvocationContext;
import java.io.Serializable;
import java.sql.SQLException;
import java.util.concurrent.ThreadLocalRandom;

/** Priorité avant celle de @Transactional (PLATFORM_BEFORE + 200) : chaque essai a sa propre transaction. */
@RetryOnDeadlock
@Interceptor
@Priority(Interceptor.Priority.PLATFORM_BEFORE + 100)
public class RetryOnDeadlockInterceptor implements Serializable {

    private static final long serialVersionUID = 1L;
    static final int MAX_TRIES = 5;
    private static final int MYSQL_DEADLOCK = 1213;

    @AroundInvoke
    public Object retry(InvocationContext context) throws Exception {
        for (int attempt = 1; ; attempt++) {
            try {
                return context.proceed();
            } catch (RuntimeException e) {
                if (attempt == MAX_TRIES || !isDeadlock(e)) {
                    throw e;
                }
                Thread.sleep(ThreadLocalRandom.current().nextLong(10, 50L * attempt)); // décalées, elles ne se rebloquent pas
            }
        }
    }

    private static boolean isDeadlock(Throwable error) {
        for (Throwable t = error; t != null; t = t.getCause()) {
            if (t instanceof SQLException sql && sql.getErrorCode() == MYSQL_DEADLOCK) {
                return true;
            }
        }
        return false;
    }
}
