CREATE TYPE expense_category AS ENUM (
    'SUPPLIES', 'EVENT', 'WELFARE', 'UTILITIES', 'TRAINING', 'OTHER'
);

CREATE TABLE expenses (
    id           UUID             PRIMARY KEY DEFAULT gen_random_uuid(),
    amount       NUMERIC(12,2)    NOT NULL,
    description  TEXT             NOT NULL,
    category     expense_category NOT NULL,
    expense_date DATE             NOT NULL,
    approved_by  VARCHAR(255),
    created_at   TIMESTAMPTZ      NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_expenses_date     ON expenses(expense_date);
CREATE INDEX idx_expenses_category ON expenses(category);
