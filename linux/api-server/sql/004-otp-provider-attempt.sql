-- Additive owned schema; NOT invoked by live installer.
USE kareta_microcore_api;
CREATE TABLE IF NOT EXISTS otp_provider_attempt (
 challenge_id CHAR(48) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,
 lease_hash CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 consent_key CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 claimed_at BIGINT UNSIGNED NOT NULL,
 finished_at BIGINT UNSIGNED NULL,
 state ENUM('dispatching','accepted','rejected','uncertain') NOT NULL,
 receipt_key CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NULL UNIQUE,
 FOREIGN KEY(challenge_id) REFERENCES otp_challenge(id),
 CHECK ((state='dispatching' AND finished_at IS NULL) OR (state<>'dispatching' AND finished_at IS NOT NULL AND finished_at>=claimed_at)),
 CHECK ((state='accepted' AND receipt_key IS NOT NULL) OR (state<>'accepted' AND receipt_key IS NULL))
) ENGINE=InnoDB;
-- No phone, OTP, token, raw message id or message content. Retention and actual owner consent authority are separate.
