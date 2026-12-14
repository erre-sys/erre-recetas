package ec.com.erre.recipes.infrastructure.in.rest;

import ec.com.erre.recipes.application.QuantityInput;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.math.BigDecimal;

/** An amount in a unit, as it comes in a request: {"quantity": "1.5", "unit": "kg"}. */
record QuantityRequest(
        @NotNull(message = "{field.required}")
                @Pattern(regexp = ApiPatterns.AMOUNT, message = "{amount.invalid}")
                String quantity,
        @NotBlank(message = "{field.required}") String unit) {

    QuantityInput toInput() {
        return new QuantityInput(new BigDecimal(quantity), unit);
    }
}
