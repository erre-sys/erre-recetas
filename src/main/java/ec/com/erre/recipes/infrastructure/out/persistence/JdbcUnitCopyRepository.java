package ec.com.erre.recipes.infrastructure.out.persistence;

import ec.com.erre.recipes.domain.Dimension;
import ec.com.erre.recipes.domain.Unit;
import ec.com.erre.recipes.domain.port.UnitCopyRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Adapter of the copy of units, in SQL: "the newest wins" is one statement (an upsert that only
 * replaces an older row), so two events at the same time cannot leave the older one.
 */
@Repository
class JdbcUnitCopyRepository implements UnitCopyRepository {

    private final JdbcClient jdbc;

    JdbcUnitCopyRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<Unit> findAll() {
        return jdbc.sql("SELECT * FROM unit_copy ORDER BY dimension, base_factor, code")
                .query((row, number) -> unit(row))
                .list();
    }

    @Override
    public Optional<Unit> findByCode(String code) {
        return jdbc.sql("SELECT * FROM unit_copy WHERE code = :code")
                .param("code", code)
                .query((row, number) -> unit(row))
                .optional();
    }

    @Override
    public boolean save(Unit unit) {
        return jdbc.sql(
                                """
                                INSERT INTO unit_copy
                                    (code, name, dimension, base_factor, standard, active, as_of)
                                VALUES (:code, :name, :dimension, :baseFactor, :standard, :active, :asOf)
                                ON CONFLICT (code) DO UPDATE SET
                                    name = EXCLUDED.name,
                                    dimension = EXCLUDED.dimension,
                                    base_factor = EXCLUDED.base_factor,
                                    standard = EXCLUDED.standard,
                                    active = EXCLUDED.active,
                                    as_of = EXCLUDED.as_of
                                WHERE unit_copy.as_of <= EXCLUDED.as_of
                                """)
                        .param("code", unit.code())
                        .param("name", unit.name())
                        .param("dimension", unit.dimension().name())
                        .param("baseFactor", unit.baseFactor())
                        .param("standard", unit.standard())
                        .param("active", unit.active())
                        .param("asOf", Timestamp.from(unit.asOf()))
                        .update()
                == 1;
    }

    private static Unit unit(ResultSet row) throws SQLException {
        return new Unit(
                row.getString("code"),
                row.getString("name"),
                Dimension.valueOf(row.getString("dimension")),
                row.getBigDecimal("base_factor"),
                row.getBoolean("standard"),
                row.getBoolean("active"),
                row.getTimestamp("as_of").toInstant());
    }
}
