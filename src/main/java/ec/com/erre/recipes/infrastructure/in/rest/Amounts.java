package ec.com.erre.recipes.infrastructure.in.rest;

import java.math.BigDecimal;

/**
 * Decimals travel as text (contract), without trailing zeros: 30.00 → "30", 0.001200 → "0.0012".
 */
final class Amounts {

    private Amounts() {}

    static String text(BigDecimal value) {
        return value == null ? null : value.stripTrailingZeros().toPlainString();
    }
}
