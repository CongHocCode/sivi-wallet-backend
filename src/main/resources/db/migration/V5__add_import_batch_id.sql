-- V5: Add import_batch_id to transactions and bills for reversible batch imports

ALTER TABLE transactions
    ADD COLUMN import_batch_id VARCHAR(36) NULL;

CREATE INDEX idx_transactions_import_batch ON transactions (import_batch_id);

ALTER TABLE bills
    ADD COLUMN import_batch_id VARCHAR(36) NULL;

CREATE INDEX idx_bills_import_batch ON bills (import_batch_id);