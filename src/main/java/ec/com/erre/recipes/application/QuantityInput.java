package ec.com.erre.recipes.application;

import java.math.BigDecimal;

/** A quantity as people write it: in any unit of its dimension (1.5 kg, 250 ml, 2 unit). */
public record QuantityInput(BigDecimal quantity, String unit) {}
