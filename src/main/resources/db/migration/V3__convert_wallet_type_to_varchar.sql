-- V3: Drop legacy Hibernate check constraint (if exists) and convert TINYINT wallet_type to VARCHAR

SET @drop_chk = (
    SELECT IF(
        COUNT(*) > 0,
        'ALTER TABLE wallets DROP CHECK wallets_chk_1',
        'SELECT 1'
    )
    FROM information_schema.TABLE_CONSTRAINTS
    WHERE CONSTRAINT_SCHEMA = DATABASE()
      AND TABLE_NAME = 'wallets'
      AND CONSTRAINT_NAME = 'wallets_chk_1'
      AND CONSTRAINT_TYPE = 'CHECK'
);
PREPARE stmt FROM @drop_chk;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

ALTER TABLE wallets MODIFY COLUMN wallet_type VARCHAR(50) NOT NULL;

UPDATE wallets
SET wallet_type = CASE wallet_type
                      WHEN '0' THEN 'CASH'
                      WHEN '1' THEN 'BANK'
                      WHEN '2' THEN 'E_WALLET'
                      ELSE wallet_type
    END
WHERE wallet_type IN ('0', '1', '2');