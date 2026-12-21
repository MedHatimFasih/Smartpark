package ma.emsi.smartpark.iot.web;

import java.io.Serializable;
import ma.emsi.smartpark.common.web.ParkingOption;

/** Place affichée dans les pages capteurs : number, zone.code, zone.label, zone.parking.name. */
public class SpotRef implements Serializable {

    private static final long serialVersionUID = 1L;

    private final long id;
    private final String number;
    private final Zone zone;

    public SpotRef(long id, String number, String zoneCode, String zoneLabel, ParkingOption parking) {
        this.id = id;
        this.number = number;
        this.zone = new Zone(zoneCode, zoneLabel, parking);
    }

    public long getId() {
        return id;
    }

    public String getNumber() {
        return number;
    }

    public Zone getZone() {
        return zone;
    }

    /** Zone de la place et son parking. */
    public static class Zone implements Serializable {

        private static final long serialVersionUID = 1L;

        private final String code;
        private final String label;
        private final ParkingOption parking;

        Zone(String code, String label, ParkingOption parking) {
            this.code = code;
            this.label = label;
            this.parking = parking;
        }

        public String getCode() {
            return code;
        }

        public String getLabel() {
            return label;
        }

        public ParkingOption getParking() {
            return parking;
        }
    }
}
