CREATE TYPE payment_status AS ENUM ('PROCESSING', 'ALLOCATED', 'UNALLOCATED', 'CANCELLED');
CREATE TYPE payment_source AS ENUM ('C2B', 'STK_PUSH');

CREATE TABLE payments (
    id                    UUID           PRIMARY KEY DEFAULT gen_random_uuid(),
    phone_number          VARCHAR(20)    NOT NULL,
    amount                NUMERIC(12,2)  NOT NULL,
    mpesa_ref             VARCHAR(50)    NOT NULL UNIQUE,
    account_reference     VARCHAR(100),
    source                payment_source NOT NULL,
    status                payment_status NOT NULL DEFAULT 'PROCESSING',
    parent_id             UUID REFERENCES parents(id) ON DELETE SET NULL,
    checkout_request_id   VARCHAR(100),
    flag_reason           VARCHAR(50),
    received_at           TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    created_at            TIMESTAMPTZ    NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_payments_phone     ON payments(phone_number);
CREATE INDEX idx_payments_mpesa_ref ON payments(mpesa_ref);
CREATE INDEX idx_payments_status    ON payments(status);
CREATE INDEX idx_payments_checkout  ON payments(checkout_request_id);

CREATE TABLE allocations (
    id               UUID          PRIMARY KEY DEFAULT gen_random_uuid(),
    payment_id       UUID          NOT NULL REFERENCES payments(id) ON DELETE CASCADE,
    child_id         UUID          NOT NULL REFERENCES children(id) ON DELETE CASCADE,
    amount_allocated NUMERIC(12,2) NOT NULL,
    allocated_by     VARCHAR(20)   NOT NULL DEFAULT 'AUTO',
    created_at       TIMESTAMPTZ   NOT NULL DEFAULT NOW(),

    UNIQUE (payment_id, child_id)
);

CREATE INDEX idx_allocations_payment ON allocations(payment_id);
CREATE INDEX idx_allocations_child   ON allocations(child_id);
