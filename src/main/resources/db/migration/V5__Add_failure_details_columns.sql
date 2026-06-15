-- Add columns for storing detailed failure information from ledger service
-- These columns enable better error tracking, analytics, and user-friendly error messages

ALTER TABLE transactions
    ADD COLUMN failure_reason_code VARCHAR(100),
    ADD COLUMN failure_category VARCHAR(50);

-- Add comments for documentation
COMMENT ON COLUMN transactions.failure_reason_code IS 'Technical failure reason code from ledger service (e.g., INSUFFICIENT_FUNDS, CARD_EXPIRED)';
COMMENT ON COLUMN transactions.failure_category IS 'Categorized failure type (ACCOUNT_ISSUE, CARD_ISSUE, MERCHANT_ISSUE, etc.)';

-- Create index for querying by failure category (useful for analytics)
CREATE INDEX idx_transactions_failure_category ON transactions(failure_category);

-- Create index for querying by failure reason code (useful for debugging)
CREATE INDEX idx_transactions_failure_reason_code ON transactions(failure_reason_code);
