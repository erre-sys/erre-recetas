-- The copy of erre-inventario that recipes costs with (ADR 0031): units, items and their costs.
-- Filled by the events of inventory; "as_of" is when inventory changed the row, so an event that
-- arrives late never replaces a newer one.

CREATE TABLE unit_copy (
    code        VARCHAR(20)    PRIMARY KEY,
    name        VARCHAR(60)    NOT NULL,
    dimension   VARCHAR(10)    NOT NULL CHECK (dimension IN ('MASS', 'VOLUME', 'COUNT')),
    base_factor NUMERIC(18, 6) NOT NULL CHECK (base_factor > 0),
    standard    BOOLEAN        NOT NULL,
    active      BOOLEAN        NOT NULL,
    as_of       TIMESTAMPTZ    NOT NULL
);

CREATE TABLE ingredient (
    item_id        UUID           PRIMARY KEY,
    name           VARCHAR(80)    NOT NULL,
    -- Lower case and without accents, for the search ("limon" finds "Limón")
    search_name    VARCHAR(80)    NOT NULL,
    kind           VARCHAR(10)    NOT NULL CHECK (kind IN ('PURCHASED', 'PREPARED')),
    category_id    UUID,
    stock_unit     VARCHAR(20)    NOT NULL,
    dimension      VARCHAR(10)    NOT NULL CHECK (dimension IN ('MASS', 'VOLUME', 'COUNT')),
    grams_per_unit NUMERIC(15, 3),
    yield_percent  NUMERIC(5, 2)  NOT NULL CHECK (yield_percent > 0 AND yield_percent <= 100),
    portion_size   NUMERIC(15, 3),
    tracks_lots    BOOLEAN        NOT NULL,
    active         BOOLEAN        NOT NULL,
    as_of          TIMESTAMPTZ    NOT NULL
);

CREATE INDEX ingredient_search_idx ON ingredient (search_name);

-- Apart from ingredient: the costs of an item may arrive before the item.
CREATE TABLE ingredient_cost (
    item_id               UUID           PRIMARY KEY,
    average_cost          NUMERIC(19, 6) NOT NULL CHECK (average_cost >= 0),
    average_cost_with_vat NUMERIC(19, 6) NOT NULL CHECK (average_cost_with_vat >= 0),
    last_cost             NUMERIC(19, 6),
    last_cost_with_vat    NUMERIC(19, 6),
    as_of                 TIMESTAMPTZ    NOT NULL
);
