package ec.com.erre.recipes.infrastructure.in.rest;

import ec.com.erre.recipes.application.UnitService;
import ec.com.erre.recipes.domain.Decimals;
import ec.com.erre.recipes.domain.Unit;
import ec.com.erre.recipes.infrastructure.security.Permissions;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** The units recipes knows, copied from inventory: {@code /units}. */
@RestController
public class UnitController {

    private final UnitService units;

    public UnitController(UnitService units) {
        this.units = units;
    }

    @GetMapping("/units")
    @PreAuthorize("hasAuthority('" + Permissions.RECIPES_READ + "')")
    public List<UnitResponse> list() {
        return units.list().stream().map(UnitResponse::from).toList();
    }

    /** Contract: {@code Unit}. */
    record UnitResponse(
            String code,
            String name,
            String dimension,
            String baseFactor,
            boolean standard,
            boolean active) {

        static UnitResponse from(Unit unit) {
            return new UnitResponse(
                    unit.code(),
                    unit.name(),
                    unit.dimension().name(),
                    Decimals.plain(unit.baseFactor()),
                    unit.standard(),
                    unit.active());
        }
    }
}
