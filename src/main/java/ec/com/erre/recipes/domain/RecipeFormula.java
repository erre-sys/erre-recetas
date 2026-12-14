package ec.com.erre.recipes.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/**
 * What a version of a recipe says: what it makes and with what. All quantities in base units.
 *
 * @param yieldQuantity how much one batch of the recipe makes (2500 g of ragú, 1 unit of sandwich)
 * @param yieldDimension of the yield: mass, volume or count
 * @param portionSize how much one portion is, in the same dimension (150 g; 1 unit)
 * @param minutes of work for one batch of the recipe; they cost minutes × cost per minute
 * @param note how it is made, free text; may be null
 */
public record RecipeFormula(
        BigDecimal yieldQuantity,
        Dimension yieldDimension,
        BigDecimal portionSize,
        int minutes,
        List<RecipeLine> lines,
        String note) {

    public static final int LINES_MAX = 50;
    public static final int NOTE_MAX = 2000;
    public static final int MINUTES_MAX = 10_000;

    public RecipeFormula {
        if (yieldQuantity == null || yieldQuantity.signum() <= 0) {
            throw new IllegalArgumentException("Yield must be positive");
        }
        if (portionSize == null || portionSize.signum() <= 0) {
            throw new IllegalArgumentException("Portion size must be positive");
        }
        if (portionSize.compareTo(yieldQuantity) > 0) {
            throw new IllegalArgumentException("A portion cannot be more than the whole yield");
        }
        if (yieldDimension == null || minutes < 0 || minutes > MINUTES_MAX) {
            throw new IllegalArgumentException(
                    "Yield dimension is required, minutes 0 to " + MINUTES_MAX);
        }
        if (lines == null || lines.isEmpty() || lines.size() > LINES_MAX) {
            throw new IllegalArgumentException("A recipe has 1 to " + LINES_MAX + " lines");
        }
        lines = List.copyOf(lines);
        if (note != null && (note.isBlank() || note.length() > NOTE_MAX)) {
            throw new IllegalArgumentException("Note must have 1 to " + NOTE_MAX + " characters");
        }
    }

    /** How many portions one batch gives: 2500 g ÷ 150 g = 16.67. */
    public BigDecimal portions() {
        return yieldQuantity.divide(portionSize, 4, RoundingMode.HALF_UP);
    }
}
