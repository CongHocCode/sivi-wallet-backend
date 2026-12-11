-- ==========================================================
-- V1: Initial Database Schema for SIVI WALLET AI
-- ==========================================================

CREATE TABLE IF NOT EXISTS users (
                                     id BIGINT AUTO_INCREMENT PRIMARY KEY,
                                     username VARCHAR(255) UNIQUE NULL,
    email VARCHAR(255) UNIQUE NULL,
    password VARCHAR(255) NULL,
    full_name VARCHAR(255) NOT NULL,
    avatar_url VARCHAR(255) NULL,
    is_guest BOOLEAN NOT NULL DEFAULT FALSE,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL
    );

CREATE TABLE IF NOT EXISTS wallets (
                                       id BIGINT AUTO_INCREMENT PRIMARY KEY,
                                       user_id BIGINT NOT NULL,
                                       name VARCHAR(255) NOT NULL,
    wallet_type VARCHAR(50) NOT NULL,
    balance DECIMAL(15, 2) NOT NULL DEFAULT 0.00,
    currency VARCHAR(10) DEFAULT 'VND',
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL
    );

CREATE TABLE IF NOT EXISTS categories (
                                          id BIGINT AUTO_INCREMENT PRIMARY KEY,
                                          user_id BIGINT NULL,
                                          name VARCHAR(255) NOT NULL,
    type VARCHAR(50) NOT NULL,
    icon_url VARCHAR(255) NULL,
    is_active BOOLEAN NOT NULL DEFAULT TRUE
    );

CREATE TABLE IF NOT EXISTS transactions (
                                            id BIGINT AUTO_INCREMENT PRIMARY KEY,
                                            wallet_id BIGINT NOT NULL,
                                            category_id BIGINT NULL,
                                            amount DECIMAL(15, 2) NOT NULL,
    type VARCHAR(50) NOT NULL,
    note TEXT NULL,
    source_type VARCHAR(50) NOT NULL,
    is_deleted BOOLEAN NOT NULL DEFAULT FALSE,
    transaction_date DATETIME(6) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    INDEX idx_wallet_date (wallet_id, transaction_date)
    );

CREATE TABLE IF NOT EXISTS app_groups (
                                          id BIGINT AUTO_INCREMENT PRIMARY KEY,
                                          name VARCHAR(255) NOT NULL,
    creator_id BIGINT NOT NULL,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL
    );

CREATE TABLE IF NOT EXISTS group_members (
                                             group_id BIGINT NOT NULL,
                                             user_id BIGINT NOT NULL,
                                             role VARCHAR(50) NOT NULL,
    joined_at DATETIME(6) NOT NULL,
    PRIMARY KEY (group_id, user_id)
    );

CREATE TABLE IF NOT EXISTS bills (
                                     id BIGINT AUTO_INCREMENT PRIMARY KEY,
                                     payer_id BIGINT NOT NULL,
                                     group_id BIGINT NULL,
                                     transaction_id BIGINT NULL UNIQUE,
                                     total_amount DECIMAL(15, 2) NOT NULL,
    description TEXT NULL,
    receipt_image_url VARCHAR(255) NULL,
    status VARCHAR(50) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL
    );

CREATE TABLE IF NOT EXISTS bill_details (
                                            id BIGINT AUTO_INCREMENT PRIMARY KEY,
                                            bill_id BIGINT NOT NULL,
                                            user_id BIGINT NOT NULL,
                                            amount_share DECIMAL(15, 2) NOT NULL,
    is_paid BOOLEAN NOT NULL DEFAULT FALSE,
    paid_at DATETIME(6) NULL,
    settlement_transaction_id BIGINT NULL
    );