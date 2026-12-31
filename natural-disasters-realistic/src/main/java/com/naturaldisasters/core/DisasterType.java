package com.naturaldisasters.core;

import javax.annotation.Nullable;
import java.util.Locale;

public enum DisasterType {
    TORNADO("tornado", "Tornado", 0.0D, 5.0D, 2.0D, "EF0 - EF5",
            "Embudo giratorio movil con succion de entidades, levantamiento de bloques y destruccion progresiva."),
    TSUNAMI("tsunami", "Tsunami", 1.0D, 5.0D, 3.0D, "Nivel 1 - 5",
            "Gran ola oceanica que avanza hacia tierra firme inundando terreno, arrastrando entidades y perdiendo fuerza en altura."),
    VOLCANO("volcano", "Erupcion Volcanica", 1.0D, 5.0D, 3.0D, "Nivel 1 - 5",
            "Actividad volcanica con columna de ceniza, proyeccion de bombas de lava, flujos magmaticos y dano termico."),
    EARTHQUAKE("earthquake", "Terremoto", 3.0D, 9.5D, 6.0D, "Magnitud 3.0 - 9.5",
            "Ondas sismicas con sacudida de camara, grietas superficiales, colapso de bloques vulnerables y derrumbes."),
    HURRICANE("hurricane", "Huracan", 1.0D, 5.0D, 3.0D, "Categoria 1 - 5",
            "Ciclon de gran escala con vientos rotatorios, lluvias torrenciales, rayos, inundaciones y danos en vegetacion."),
    THUNDERSTORM("thunderstorm", "Tormenta Electrica Extrema", 1.0D, 5.0D, 3.0D, "Nivel 1 - 5",
            "Tormenta severa con descargas electricas frecuentes, cielo oscurecido, lluvia intensa e incendios por rayos."),
    BLIZZARD("blizzard", "Ventisca", 1.0D, 5.0D, 3.0D, "Nivel 1 - 5",
            "Tormenta invernal con vientos helados, visibilidad reducida, acumulacion progresiva de nieve y congelacion."),
    WILDFIRE("wildfire", "Incendio Forestal", 1.0D, 5.0D, 3.0D, "Nivel 1 - 5",
            "Fuego forestal guiado por el viento que se propaga entre vegetacion generando humo, brasas y cenizas.");

    private final String id;
    private final String displayName;
    private final double minIntensity;
    private final double maxIntensity;
    private final double defaultIntensity;
    private final String scaleLabel;
    private final String description;

    DisasterType(String id, String displayName, double minIntensity, double maxIntensity,
                 double defaultIntensity, String scaleLabel, String description) {
        this.id = id;
        this.displayName = displayName;
        this.minIntensity = minIntensity;
        this.maxIntensity = maxIntensity;
        this.defaultIntensity = defaultIntensity;
        this.scaleLabel = scaleLabel;
        this.description = description;
    }

    public String getId() {
        return id;
    }

    public String getDisplayName() {
        return displayName;
    }

    public double getMinIntensity() {
        return minIntensity;
    }

    public double getMaxIntensity() {
        return maxIntensity;
    }

    public double getDefaultIntensity() {
        return defaultIntensity;
    }

    public String getScaleLabel() {
        return scaleLabel;
    }

    public String getDescription() {
        return description;
    }

    public String formatIntensity(double value) {
        return switch (this) {
            case TORNADO -> "EF" + (int) Math.round(value);
            case EARTHQUAKE -> String.format(Locale.ROOT, "M%.1f", value);
            case HURRICANE -> "Cat. " + (int) Math.round(value);
            default -> "Nv. " + (int) Math.round(value);
        };
    }

    @Nullable
    public static DisasterType byId(String id) {
        String normalized = id.toLowerCase(Locale.ROOT).trim();
        for (DisasterType type : values()) {
            if (type.id.equals(normalized)) {
                return type;
            }
        }
        return null;
    }
}
