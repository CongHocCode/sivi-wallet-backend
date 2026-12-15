-- V2: Add created_by_user_id to isolate guest users per creator

ALTER TABLE users
    ADD COLUMN created_by_user_id BIGINT NULL;

CREATE INDEX idx_users_guest_creator ON users (is_guest, created_by_user_id);