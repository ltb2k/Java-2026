package vn.edu.mushroom.entity.enums;

public enum SensorType {
    TEMPERATURE,
    HUMIDITY,
    LIGHT,
    CO2;

    public String defaultUnit() {
        return switch (this) {
            case TEMPERATURE -> "°C";
            case HUMIDITY -> "%";
            case LIGHT -> "lux";
            case CO2 -> "ppm";
        };
    }
}
