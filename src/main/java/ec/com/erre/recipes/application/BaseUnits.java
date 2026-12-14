package ec.com.erre.recipes.application;

import ec.com.erre.recipes.domain.Dimension;

/** The base unit of each dimension, the one every quantity is stored in (as in inventory). */
public final class BaseUnits {

    private BaseUnits() {}

    public static String of(Dimension dimension) {
        return switch (dimension) {
            case MASS -> "g";
            case VOLUME -> "ml";
            case COUNT -> "unit";
        };
    }
}
