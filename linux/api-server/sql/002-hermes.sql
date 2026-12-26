-- Additive owned schema only. Do not run against an existing legacy app database.
USE kareta_microcore_api;
CREATE TABLE IF NOT EXISTS hermes_event_claim (
 event_id CHAR(64) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,
 fingerprint CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 subject_id CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 channel ENUM('bot','whatsapp') NOT NULL, kind ENUM('message','delivery') NOT NULL,
 received_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
 INDEX retention(received_at)
) ENGINE=InnoDB;
CREATE TABLE IF NOT EXISTS hermes_inbox (
 event_id CHAR(64) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,
 encrypted_body VARBINARY(4200) NOT NULL,
 FOREIGN KEY(event_id) REFERENCES hermes_event_claim(event_id) ON DELETE CASCADE
) ENGINE=InnoDB;
CREATE TABLE IF NOT EXISTS hermes_delivery (
 event_id CHAR(64) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,
 state ENUM('sent','delivered','read','failed') NOT NULL,
 FOREIGN KEY(event_id) REFERENCES hermes_event_claim(event_id) ON DELETE CASCADE
) ENGINE=InnoDB;
-- Dedicated write account must be provisioned separately; do not expand the catalog reader.
-- No OTP, message sending, auto completion, or external provider credentials in these tables.
