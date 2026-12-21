package ma.emsi.smartpark.contract;

import java.util.Optional;
import ma.emsi.smartpark.contract.dto.QrCode;

/**
 * QR Code d'une réservation.
 * Fourni par M7 (Ahmed), utilisé par M5. L'appelant vérifie que l'utilisateur peut voir la réservation.
 */
public interface QrCodeService {

    /** QR d'entrée si la réservation est confirmée, QR de sortie si elle est en cours, sinon vide. */
    Optional<QrCode> current(long reservationId);
}
