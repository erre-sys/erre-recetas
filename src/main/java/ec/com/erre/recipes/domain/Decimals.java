package ec.com.erre.recipes.domain;

import java.math.BigDecimal;

/**
 * Decimals as text, the way the API and the events carry them: without trailing zeros and never in
 * scientific notation. 30.00 → "30", 0.001200 → "0.0012", 2500.000 → "2500".
 */
public final class Decimals {

    private Decimals() {}

    public static String plain(BigDecimal value) {
        return value == null ? null : value.stripTrailingZeros().toPlainString();
    }
}
