package ma.emsi.smartpark.iot.service;

import java.lang.reflect.Field;
import ma.emsi.smartpark.common.model.BaseEntity;
import ma.emsi.smartpark.iot.model.Sensor;

/** Capteurs pour les tests : l'identifiant est normalement donné par MySQL. */
final class TestSensors {

    private TestSensors() {
    }

    static Sensor assigned(Long id, String code, Long spotId) {
        Sensor sensor = new Sensor(code);
        sensor.assignTo(spotId);
        try {
            Field field = BaseEntity.class.getDeclaredField("id");
            field.setAccessible(true);
            field.set(sensor, id);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        return sensor;
    }
}
