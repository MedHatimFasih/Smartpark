package ma.emsi.smartpark.payment.model;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** Numérotation des factures SP-AAAA-NNNNNN. */
class InvoiceSequenceTest {

    @Test
    void numbersAreSequentialAndPadded() {
        InvoiceSequence sequence = new InvoiceSequence(2026);
        assertEquals("SP-2026-000001", sequence.next());
        assertEquals("SP-2026-000002", sequence.next());
        assertEquals(2, sequence.getLastNumber());
    }
}
