CREATE TABLE idempotency_records (
    idempotency_key VARCHAR(255) PRIMARY KEY,
    transaction_id UUID NOT NULL,
    cached_status VARCHAR(255) NOT NULL,
    cached_response_json TEXT,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL,
    CONSTRAINT fk_idempotency_transaction FOREIGN KEY (transaction_id) REFERENCES transactions(id) ON DELETE CASCADE
);

CREATE INDEX idx_idempotency_records_transaction_id ON idempotency_records(transaction_id);
CREATE INDEX idx_idempotency_records_created_at ON idempotency_records(created_at);

