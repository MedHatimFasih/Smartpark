package ma.emsi.smartpark.common.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import jakarta.interceptor.InvocationContext;
import jakarta.persistence.PersistenceException;
import java.sql.SQLException;
import org.junit.jupiter.api.Test;

class RetryOnDeadlockInterceptorTest {

    private final RetryOnDeadlockInterceptor interceptor = new RetryOnDeadlockInterceptor();
    private final InvocationContext context = mock(InvocationContext.class);

    private static PersistenceException sqlError(int code) {
        return new PersistenceException(new SQLException("erreur", "40001", code));
    }

    @Test
    void retriesAfterADeadlock() throws Exception {
        when(context.proceed()).thenThrow(sqlError(1213)).thenThrow(sqlError(1213)).thenReturn("ok");
        assertEquals("ok", interceptor.retry(context));
        verify(context, times(3)).proceed();
    }

    @Test
    void givesUpAfterFiveTries() throws Exception {
        when(context.proceed()).thenThrow(sqlError(1213));
        assertThrows(PersistenceException.class, () -> interceptor.retry(context));
        verify(context, times(5)).proceed();
    }

    @Test
    void neverRetriesAnotherError() throws Exception {
        PersistenceException duplicate = sqlError(1062);
        when(context.proceed()).thenThrow(duplicate);
        assertSame(duplicate, assertThrows(PersistenceException.class, () -> interceptor.retry(context)));
        verify(context, times(1)).proceed();
    }
}
