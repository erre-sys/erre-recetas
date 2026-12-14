package ec.com.erre.recipes.infrastructure.in.rest;

import ec.com.erre.recipes.domain.Decimals;
import java.math.BigDecimal;

/** A quantity in its base unit, as the API answers it (contract: {@code BaseQuantity}). */
record QuantityResponse(String quantity, String unit) {

    static QuantityResponse of(BigDecimal quantity, String unit) {
        return new QuantityResponse(Decimals.plain(quantity), unit);
    }
}
