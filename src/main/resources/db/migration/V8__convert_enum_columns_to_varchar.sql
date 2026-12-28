-- V8: Convert legacy Hibernate ENUM columns to VARCHAR(50) for future extensibility

ALTER TABLE transactions MODIFY COLUMN type VARCHAR(50) NOT NULL;

ALTER TABLE transactions MODIFY COLUMN source_type VARCHAR(50) NOT NULL;

ALTER TABLE categories MODIFY COLUMN type VARCHAR(50) NOT NULL;

ALTER TABLE group_members MODIFY COLUMN role VARCHAR(50) NOT NULL;

ALTER TABLE bills MODIFY COLUMN status VARCHAR(50) NOT NULL;