-- Isolated additive laboratory contract; never invoked by the current installer.
-- Explicit operator binds the 4096 global row to its stable secret fingerprint.
-- No lazy insertion in gateway. Replaying seeding leaves all prior rows intact.
USE kareta_microcore_api;
CREATE TABLE IF NOT EXISTS otp_ingress_budget (
 bucket_id SMALLINT UNSIGNED PRIMARY KEY,
 history_json VARCHAR(4096) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 last_seen BIGINT UNSIGNED NOT NULL,
 binding_id CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NULL,
 CHECK (bucket_id<=4096),
 CHECK (bucket_id=4096 OR binding_id IS NULL)
) ENGINE=InnoDB;
INSERT INTO otp_ingress_budget(bucket_id,history_json,last_seen,binding_id)
SELECT seq.bucket_id,'[]',0,NULL FROM (
 SELECT a.n+10*b.n+100*c.n+1000*d.n AS bucket_id
 FROM (SELECT 0 n UNION ALL SELECT 1 UNION ALL SELECT 2 UNION ALL SELECT 3 UNION ALL SELECT 4 UNION ALL SELECT 5 UNION ALL SELECT 6 UNION ALL SELECT 7 UNION ALL SELECT 8 UNION ALL SELECT 9) a
 CROSS JOIN (SELECT 0 n UNION ALL SELECT 1 UNION ALL SELECT 2 UNION ALL SELECT 3 UNION ALL SELECT 4 UNION ALL SELECT 5 UNION ALL SELECT 6 UNION ALL SELECT 7 UNION ALL SELECT 8 UNION ALL SELECT 9) b
 CROSS JOIN (SELECT 0 n UNION ALL SELECT 1 UNION ALL SELECT 2 UNION ALL SELECT 3 UNION ALL SELECT 4 UNION ALL SELECT 5 UNION ALL SELECT 6 UNION ALL SELECT 7 UNION ALL SELECT 8 UNION ALL SELECT 9) c
 CROSS JOIN (SELECT 0 n UNION ALL SELECT 1 UNION ALL SELECT 2 UNION ALL SELECT 3 UNION ALL SELECT 4) d
) seq LEFT JOIN otp_ingress_budget existing ON existing.bucket_id=seq.bucket_id
WHERE seq.bucket_id<=4096 AND existing.bucket_id IS NULL;
