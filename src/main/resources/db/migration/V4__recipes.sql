-- Recipes and their versions (discovery of recetas). Every change of the formula is a new
-- version; the recipe points to the current one. Quantities in base units (g, ml, unit).

CREATE TABLE recipe (
    id               UUID         PRIMARY KEY,
    name             VARCHAR(80)  NOT NULL,
    -- Lower case and without accents, for the search
    search_name      VARCHAR(80)  NOT NULL,
    mode             VARCHAR(10)  NOT NULL CHECK (mode IN ('BATCH', 'TO_ORDER')),
    -- The PREPARED item of inventory a BATCH recipe makes
    produced_item_id UUID,
    author           VARCHAR(100) NOT NULL,
    active           BOOLEAN      NOT NULL,
    current_version  INTEGER      NOT NULL CHECK (current_version >= 1),
    created_by       VARCHAR(100) NOT NULL,
    created_at       TIMESTAMPTZ  NOT NULL,
    updated_by       VARCHAR(100),
    updated_at       TIMESTAMPTZ,
    CONSTRAINT recipe_batch_makes_an_item CHECK ((mode = 'BATCH') = (produced_item_id IS NOT NULL))
);

CREATE UNIQUE INDEX recipe_name_idx ON recipe (lower(trim(name)));
CREATE INDEX recipe_search_idx ON recipe (search_name);

-- "Aplica para"
CREATE TABLE recipe_meal_time (
    recipe_id    UUID NOT NULL REFERENCES recipe (id),
    meal_time_id UUID NOT NULL REFERENCES meal_time (id),
    PRIMARY KEY (recipe_id, meal_time_id)
);

CREATE TABLE recipe_version (
    recipe_id       UUID           NOT NULL REFERENCES recipe (id),
    number          INTEGER        NOT NULL CHECK (number >= 1),
    valid_from      TIMESTAMPTZ    NOT NULL,
    yield_quantity  NUMERIC(15, 3) NOT NULL CHECK (yield_quantity > 0),
    yield_dimension VARCHAR(10)    NOT NULL CHECK (yield_dimension IN ('MASS', 'VOLUME', 'COUNT')),
    portion_size    NUMERIC(15, 3) NOT NULL CHECK (portion_size > 0),
    minutes         INTEGER        NOT NULL CHECK (minutes >= 0),
    note            VARCHAR(2000),
    created_by      VARCHAR(100)   NOT NULL,
    PRIMARY KEY (recipe_id, number),
    CONSTRAINT recipe_version_portion_fits CHECK (portion_size <= yield_quantity)
);

-- An item of inventory or a sub-recipe, one of them
CREATE TABLE recipe_line (
    recipe_id      UUID           NOT NULL,
    version_number INTEGER        NOT NULL,
    position       INTEGER        NOT NULL,
    item_id        UUID,
    sub_recipe_id  UUID           REFERENCES recipe (id),
    quantity       NUMERIC(15, 3) NOT NULL CHECK (quantity > 0),
    PRIMARY KEY (recipe_id, version_number, position),
    FOREIGN KEY (recipe_id, version_number) REFERENCES recipe_version (recipe_id, number),
    CONSTRAINT recipe_line_item_or_recipe CHECK ((item_id IS NULL) <> (sub_recipe_id IS NULL))
);
