package ma.emsi.smartpark.contract.dto;

import java.time.LocalDateTime;

/** QR Code à présenter à l'agent. direction : ENTRY ou EXIT. image : PNG prêt à afficher (data URI). */
public record QrCode(String direction, String token, LocalDateTime expiresAt, String image) {
}
