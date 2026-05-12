CREATE TABLE special_funds (
    id         UUID          PRIMARY KEY DEFAULT gen_random_uuid(),
    name       VARCHAR(100)  NOT NULL UNIQUE,
    balance    NUMERIC(12,2) NOT NULL DEFAULT 0.00,
    created_at TIMESTAMPTZ   NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ   NOT NULL DEFAULT NOW()
);

CREATE TABLE special_fund_transactions (
    id            UUID          PRIMARY KEY DEFAULT gen_random_uuid(),
    fund_id       UUID          NOT NULL REFERENCES special_funds(id),
    payment_id    UUID          REFERENCES payments(id) ON DELETE SET NULL,
    amount        NUMERIC(12,2) NOT NULL,
    direction     VARCHAR(5)    NOT NULL CHECK (direction IN ('IN', 'OUT')),
    description   TEXT,
    transacted_at TIMESTAMPTZ   NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_sft_fund    ON special_fund_transactions(fund_id);
CREATE INDEX idx_sft_payment ON special_fund_transactions(payment_id);

INSERT INTO special_funds (name, balance) VALUES ('BIRTHDAY', 0.00);
