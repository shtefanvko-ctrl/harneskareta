-- New dedicated catalog schema. Never run against a legacy KARETA database.
CREATE DATABASE IF NOT EXISTS kareta_microcore_api CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE kareta_microcore_api;
CREATE TABLE IF NOT EXISTS public_service (
 id VARCHAR(96) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,
 name VARCHAR(120) NOT NULL, short_desc VARCHAR(160) NOT NULL DEFAULT '',
 active BOOLEAN NOT NULL DEFAULT FALSE, published BOOLEAN NOT NULL DEFAULT FALSE,
 source_ref VARCHAR(255) NOT NULL,
 CHECK (CHAR_LENGTH(name)>0 AND CHAR_LENGTH(source_ref)>0),
 INDEX public_feed (published,active,id)
) ENGINE=InnoDB;
CREATE TABLE IF NOT EXISTS public_provider (
 id VARCHAR(96) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,
 kind ENUM('masters','stations') NOT NULL,
 name VARCHAR(120) NOT NULL, spec VARCHAR(100) NOT NULL DEFAULT '', city VARCHAR(80) NOT NULL DEFAULT '',
 published BOOLEAN NOT NULL DEFAULT FALSE, source_ref VARCHAR(255) NOT NULL,
 CHECK (CHAR_LENGTH(name)>0 AND CHAR_LENGTH(source_ref)>0),
 INDEX public_feed (kind,published,id)
) ENGINE=InnoDB;
-- Privileges: installer creates a dedicated local query-only account. No grants to existing app accounts.
