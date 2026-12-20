package ma.emsi.smartpark.payment.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Dernier numéro de facture de l'année (table invoice_sequence), verrouillé pendant l'émission. */
@Entity
@Table(name = "invoice_sequence")
public class InvoiceSequence {

    @Id
    @Column(name = "year")
    private short year;

    @Column(name = "last_number", nullable = false)
    private int lastNumber;

    protected InvoiceSequence() {
    }

    public InvoiceSequence(int year) {
        this.year = (short) year;
    }

    /** Numéro suivant, au format SP-AAAA-NNNNNN. */
    public String next() {
        lastNumber++;
        return String.format("SP-%04d-%06d", year, lastNumber);
    }

    public int getYear() {
        return year;
    }

    public int getLastNumber() {
        return lastNumber;
    }
}
