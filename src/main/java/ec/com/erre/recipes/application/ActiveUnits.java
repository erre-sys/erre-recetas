package ec.com.erre.recipes.application;

import ec.com.erre.recipes.domain.Unit;
import ec.com.erre.recipes.domain.port.UnitCopyRepository;

/** The units a quantity may be written in: they are in the copy of inventory and active. */
final class ActiveUnits {

    private ActiveUnits() {}

    /**
     * The unit with that code.
     *
     * @param field where the code came from, to say which field is wrong
     */
    static Unit find(UnitCopyRepository units, String code, String field) {
        if (code == null) {
            throw new InvalidFieldException(field, "field.required");
        }
        var unit =
                units.findByCode(code)
                        .orElseThrow(() -> new InvalidFieldException(field, "unit.notFound"));
        if (!unit.active()) {
            throw new InvalidFieldException(field, "unit.inactive");
        }
        return unit;
    }
}
