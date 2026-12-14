-- How the business costs its recipes: one row per installation (id 1), and its indirect costs.
CREATE TABLE cost_settings (
    id                       SMALLINT       PRIMARY KEY CHECK (id = 1),
    cost_per_minute          NUMERIC(19, 6) NOT NULL CHECK (cost_per_minute >= 0),
    contingency_percent      NUMERIC(5, 2)  NOT NULL CHECK (contingency_percent BETWEEN 0 AND 100),
    target_food_cost_percent NUMERIC(5, 2)  NOT NULL
        CHECK (target_food_cost_percent > 0 AND target_food_cost_percent <= 100),
    cost_basis               VARCHAR(12)    NOT NULL CHECK (cost_basis IN ('WITHOUT_VAT', 'WITH_VAT')),
    created_by               VARCHAR(100)   NOT NULL,
    created_at               TIMESTAMPTZ    NOT NULL,
    updated_by               VARCHAR(100),
    updated_at               TIMESTAMPTZ
);

CREATE TABLE cost_settings_indirect (
    settings_id SMALLINT       NOT NULL REFERENCES cost_settings (id),
    position    INTEGER        NOT NULL,
    name        VARCHAR(60)    NOT NULL,
    kind        VARCHAR(12)    NOT NULL CHECK (kind IN ('PER_PORTION', 'PERCENT')),
    value       NUMERIC(19, 6) NOT NULL CHECK (value >= 0),
    PRIMARY KEY (settings_id, position)
);

-- "Aplica para": when a recipe is served. The business keeps the list.
CREATE TABLE meal_time (
    id         UUID         PRIMARY KEY,
    name       VARCHAR(40)  NOT NULL,
    position   INTEGER      NOT NULL CHECK (position >= 0),
    active     BOOLEAN      NOT NULL,
    created_by VARCHAR(100) NOT NULL,
    created_at TIMESTAMPTZ  NOT NULL,
    updated_by VARCHAR(100),
    updated_at TIMESTAMPTZ
);

CREATE UNIQUE INDEX meal_time_name_idx ON meal_time (lower(trim(name)));

-- The usual ones, to start with; the business changes them
INSERT INTO meal_time (id, name, position, active, created_by, created_at) VALUES
    ('7a1f0b3e-5d43-4f3a-9a51-0c6f2b1e0001', 'Desayuno', 0, TRUE, 'system', now()),
    ('7a1f0b3e-5d43-4f3a-9a51-0c6f2b1e0002', 'Almuerzo', 1, TRUE, 'system', now()),
    ('7a1f0b3e-5d43-4f3a-9a51-0c6f2b1e0003', 'Cena', 2, TRUE, 'system', now()),
    ('7a1f0b3e-5d43-4f3a-9a51-0c6f2b1e0004', 'Para picar', 3, TRUE, 'system', now());
