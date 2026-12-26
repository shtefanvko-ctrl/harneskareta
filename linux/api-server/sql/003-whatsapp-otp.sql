-- Owned schema; future migration, not invoked by current installer.
USE kareta_microcore_api;
CREATE TABLE IF NOT EXISTS otp_subject_gate (
 phone_key CHAR(64) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,
 last_issue BIGINT UNSIGNED NULL,
 current_id CHAR(48) CHARACTER SET ascii COLLATE ascii_bin NULL
) ENGINE=InnoDB;
CREATE TABLE IF NOT EXISTS otp_rate_scope (
 scope_key CHAR(64) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,
 last_seen BIGINT UNSIGNED NOT NULL DEFAULT 0,
 issued_times VARCHAR(4096) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT '[]',
 INDEX retention(last_seen)
) ENGINE=InnoDB;
CREATE TABLE IF NOT EXISTS otp_challenge (
 id CHAR(48) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,
 phone_key CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 nonce_key CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 request_key CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 code_hash CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 created_at BIGINT UNSIGNED NOT NULL,
 expires_at BIGINT UNSIGNED NOT NULL,
 attempts TINYINT UNSIGNED NOT NULL,
 state ENUM('pending_delivery','delivery_failed','active','consumed','expired','locked','superseded') NOT NULL,
 UNIQUE KEY request_nonce(phone_key,nonce_key,request_key),
 INDEX retention(expires_at),
 CHECK (expires_at>created_at AND attempts<=5),
 CHECK ((state IN ('pending_delivery','active') AND code_hash<>'0000000000000000000000000000000000000000000000000000000000000000') OR
        (state NOT IN ('pending_delivery','active') AND code_hash='0000000000000000000000000000000000000000000000000000000000000000')),
 FOREIGN KEY(phone_key) REFERENCES otp_subject_gate(phone_key)
) ENGINE=InnoDB;
-- Separate least-privilege OTP account, not Hermes writer or public catalog reader.
-- No plaintext phone/code, no real sessions, no provider tokens.
