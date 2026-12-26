-- Additive isolated contract, not applied by the existing installer.
-- No enrollment route or user/account mapping. Registry owner separate from proof checker.
USE kareta_microcore_api;
CREATE TABLE IF NOT EXISTS otp_device_authority (
 device_key CHAR(64) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,
 public_key CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL UNIQUE,
 state ENUM('approved','revoked') NOT NULL,
 approved_at BIGINT UNSIGNED NOT NULL,
 revoked_at BIGINT UNSIGNED NULL,
 CHECK ((state='approved' AND revoked_at IS NULL) OR
        (state='revoked' AND revoked_at IS NOT NULL AND revoked_at>=approved_at))
) ENGINE=InnoDB;
-- At most one current window per already registered device. No raw nonce, body,
-- body digest, signature, IP or phone is persisted.
CREATE TABLE IF NOT EXISTS otp_device_proof_window (
 device_key CHAR(64) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,
 nonce_hash CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL UNIQUE,
 action ENUM('auth.whatsapp.request','auth.whatsapp.verify') NOT NULL,
 body_binding CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 issued_at BIGINT UNSIGNED NOT NULL,
 expires_at BIGINT UNSIGNED NOT NULL,
 consumed_at BIGINT UNSIGNED NULL,
 reserve_times_json VARCHAR(512) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 INDEX retention(expires_at),
 CHECK (expires_at=issued_at+60),
 CHECK (consumed_at IS NULL OR (consumed_at>=issued_at AND consumed_at<expires_at)),
 FOREIGN KEY(device_key) REFERENCES otp_device_authority(device_key)
) ENGINE=InnoDB;
