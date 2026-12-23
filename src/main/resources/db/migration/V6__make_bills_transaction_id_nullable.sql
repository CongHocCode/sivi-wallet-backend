-- V6: Make bills.transaction_id nullable for third-party bills and backup imports

ALTER TABLE bills MODIFY COLUMN transaction_id BIGINT NULL;