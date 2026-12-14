package ec.com.erre.recipes.application;

import java.util.List;

/** The formula of a version as it comes: yield, portion and lines in any unit. */
public record FormulaInput(
        QuantityInput yield,
        QuantityInput portionSize,
        int minutes,
        List<LineInput> lines,
        String note) {}
