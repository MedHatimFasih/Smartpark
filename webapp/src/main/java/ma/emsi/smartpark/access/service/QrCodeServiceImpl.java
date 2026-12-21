package ma.emsi.smartpark.access.service;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.WriterException;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.qrcode.QRCodeWriter;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.Optional;
import ma.emsi.smartpark.access.model.Direction;
import ma.emsi.smartpark.access.repository.AccessRepository;
import ma.emsi.smartpark.access.repository.AccessRepository.Nonce;
import ma.emsi.smartpark.access.service.QrSigner.Payload;
import ma.emsi.smartpark.common.enums.ReservationStatus;
import ma.emsi.smartpark.contract.QrCodeService;
import ma.emsi.smartpark.contract.ReservationAccessService;
import ma.emsi.smartpark.contract.dto.QrCode;
import ma.emsi.smartpark.contract.dto.ReservationAccess;

/** QR Code affiché au conducteur : jeton signé et image PNG faite par ZXing sur le serveur. */
@ApplicationScoped
public class QrCodeServiceImpl implements QrCodeService {

    /** La sortie reste possible après la fin du créneau, avec pénalité. Au-delà, rouvrir la page donne un nouveau QR. */
    private static final Duration EXIT_VALIDITY = Duration.ofDays(1);
    private static final int IMAGE_SIZE = 260;

    @Inject
    private ReservationAccessService reservations;

    @Inject
    private AccessRepository access;

    @Inject
    private QrSigner signer;

    @Override
    @Transactional
    public Optional<QrCode> current(long reservationId) {
        return reservations.find(reservationId).flatMap(this::build);
    }

    private Optional<QrCode> build(ReservationAccess r) {
        if (r.status() != ReservationStatus.CONFIRMEE && r.status() != ReservationStatus.EN_COURS) {
            return Optional.empty();
        }
        Direction direction = r.status() == ReservationStatus.CONFIRMEE ? Direction.ENTRY : Direction.EXIT;
        LocalDateTime expiresAt = r.end();
        if (direction == Direction.EXIT) {
            LocalDateTime now = PassageService.nowUtc();
            expiresAt = (now.isAfter(r.end()) ? now : r.end()).plus(EXIT_VALIDITY);
        }
        Nonce nonce = access.nonce(r.id(), direction, QrSigner.newNonce(), expiresAt);
        String token = signer.sign(new Payload(r.id(), r.parkingId(), direction, expiresAt, nonce.value()));
        return Optional.of(new QrCode(direction.name(), token, expiresAt, image(token)));
    }

    private static String image(String token) {
        try {
            ByteArrayOutputStream png = new ByteArrayOutputStream();
            MatrixToImageWriter.writeToStream(new QRCodeWriter().encode(token, BarcodeFormat.QR_CODE, IMAGE_SIZE, IMAGE_SIZE), "PNG", png);
            return "data:image/png;base64," + Base64.getEncoder().encodeToString(png.toByteArray());
        } catch (WriterException | IOException e) {
            throw new IllegalStateException("Image du QR Code impossible", e);
        }
    }
}
