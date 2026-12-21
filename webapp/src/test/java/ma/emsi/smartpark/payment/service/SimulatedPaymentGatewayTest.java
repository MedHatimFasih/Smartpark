package ma.emsi.smartpark.payment.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import ma.emsi.smartpark.common.error.BusinessException;
import org.junit.jupiter.api.Test;

/** Passerelle simulée et contrôles de carte (M8). */
class SimulatedPaymentGatewayTest {

    private final SimulatedPaymentGateway gateway = new SimulatedPaymentGateway();

    @Test
    void cardEndingWith0000IsRefused() {
        PaymentGateway.Response r = gateway.authorize("4000 0000 0000 0000", new BigDecimal("30.60"));
        assertFalse(r.approved());
        assertTrue(r.transactionRef().startsWith("SIM-"));
    }

    @Test
    void otherCardsAreAccepted() {
        PaymentGateway.Response a = gateway.authorize("4242-4242-4242-4242", new BigDecimal("30.60"));
        PaymentGateway.Response b = gateway.authorize("4242424242424242", new BigDecimal("1.00"));
        assertTrue(a.approved());
        assertNotEquals(a.transactionRef(), b.transactionRef());
    }

    @Test
    void malformedCardOrAmountIsRefused() {
        assertFalse(gateway.authorize("1234", BigDecimal.TEN).approved());
        assertFalse(gateway.authorize("4242424242424242", BigDecimal.ZERO).approved());
    }

    @Test
    void onlyLastFourDigitsAreKept() {
        assertEquals("4242", CardRules.last4("4242 4242 4242 4242"));
    }

    @Test
    void cardChecks() {
        LocalDate today = LocalDate.of(2026, 12, 20);
        CardRules.check("4242424242424242", "A. Driver", "12/26", today);
        assertThrows(BusinessException.class, () -> CardRules.check("4242424242424242", "A. Driver", "11/26", today));
        assertThrows(BusinessException.class, () -> CardRules.check("4242424242424242", " ", "12/27", today));
        assertThrows(BusinessException.class, () -> CardRules.check("4242424242424242", "A. Driver", "13/27", today));
        assertThrows(BusinessException.class, () -> CardRules.check("42", "A. Driver", "12/27", today));
    }
}
