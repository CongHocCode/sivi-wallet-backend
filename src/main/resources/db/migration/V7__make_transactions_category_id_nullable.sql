-- V7: Make transactions.category_id nullable for TRANSFER and ADJUSTMENT transactions

ALTER TABLE transactions MODIFY COLUMN category_id BIGINT NULL;