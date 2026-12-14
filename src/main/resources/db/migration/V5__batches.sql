-- Batches (tandas) of BATCH recipes, produced by erre-inventario (ADR 0031). A batch starts
-- PENDING; inventory answers once, APPLIED or REJECTED. Quantities in base units (g, ml, unit).

CREATE TABLE batch (
    id                 UUID           PRIMARY KEY,
    recipe_id          UUID           NOT NULL,
    recipe_version     INTEGER        NOT NULL,
    -- The name when it was made, for the history and the bell
    recipe_name        VARCHAR(80)    NOT NULL,
    produced_item_id   UUID           NOT NULL,
    quantity           NUMERIC(19, 3) NOT NULL CHECK (quantity > 0),
    unit               VARCHAR(20)    NOT NULL,
    lot_code           VARCHAR(40),
    expiry_date        DATE,
    note               VARCHAR(200),
    status             VARCHAR(10)    NOT NULL CHECK (status IN ('PENDING', 'APPLIED', 'REJECTED')),
    -- The answer of inventory
    production_id      UUID,
    production_number  BIGINT,
    unit_cost          NUMERIC(19, 8),
    unit_cost_with_vat NUMERIC(19, 8),
    rejection_code     VARCHAR(40),
    rejection_detail   VARCHAR(500),
    answered_at        TIMESTAMPTZ,
    created_by         VARCHAR(100)   NOT NULL,
    created_at         TIMESTAMPTZ    NOT NULL,
    CONSTRAINT batch_recipe_version_fk FOREIGN KEY (recipe_id, recipe_version)
        REFERENCES recipe_version (recipe_id, number),
    CONSTRAINT batch_answered CHECK ((status = 'PENDING') = (answered_at IS NULL))
);

CREATE INDEX batch_recipe_idx ON batch (recipe_id, created_at DESC);
CREATE INDEX batch_status_idx ON batch (status, created_at DESC);

-- What a batch takes from inventory, as it was sent
CREATE TABLE batch_consumption (
    batch_id  UUID           NOT NULL REFERENCES batch (id),
    position  INTEGER        NOT NULL,
    item_id   UUID           NOT NULL,
    quantity  NUMERIC(19, 3) NOT NULL CHECK (quantity > 0),
    unit      VARCHAR(20)    NOT NULL,
    PRIMARY KEY (batch_id, position)
);
