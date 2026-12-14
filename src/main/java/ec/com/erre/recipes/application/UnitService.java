package ec.com.erre.recipes.application;

import ec.com.erre.recipes.domain.Unit;
import ec.com.erre.recipes.domain.port.UnitCopyRepository;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The units recipes knows (copied from inventory), to show and read quantities. */
@Service
@Transactional(readOnly = true)
public class UnitService {

    private final UnitCopyRepository units;

    public UnitService(UnitCopyRepository units) {
        this.units = units;
    }

    public List<Unit> list() {
        return units.findAll();
    }
}
