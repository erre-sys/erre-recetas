package ec.com.erre.recipes;

import ec.com.erre.recipes.domain.Dimension;
import ec.com.erre.recipes.domain.Unit;
import ec.com.erre.recipes.domain.port.UnitCopyRepository;
import java.math.BigDecimal;
import java.time.Instant;

/** The units the API tests write quantities in (g, kg, ml), as inventory sends them. */
final class StandardUnits {

    private StandardUnits() {}

    static void copy(UnitCopyRepository units, Instant asOf) {
        units.save(new Unit("g", "Gramo", Dimension.MASS, BigDecimal.ONE, true, true, asOf));
        units.save(
                new Unit(
                        "kg",
                        "Kilogramo",
                        Dimension.MASS,
                        new BigDecimal("1000"),
                        true,
                        true,
                        asOf));
        units.save(new Unit("ml", "Mililitro", Dimension.VOLUME, BigDecimal.ONE, true, true, asOf));
    }
}
