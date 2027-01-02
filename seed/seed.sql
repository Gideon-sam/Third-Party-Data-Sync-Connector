-- Seed data: 10 connections, 100,000 records, 100,000 runs and their errors.
-- It is safe to run again: it only replaces the connections named "Seed company ...".

SET SESSION cte_max_recursion_depth = 100000;

-- Also deletes their mappings, records, runs and errors (ON DELETE CASCADE)
DELETE FROM connection WHERE name LIKE 'Seed company %';

-- 10080 minutes = 1 week, so the timer does not sync all 10 during a demo.
-- last_sync_at is set at once, or the timer would think they never synced
INSERT INTO connection (name, base_url, resource_path, external_key_field, interval_minutes, active, last_sync_at)
WITH RECURSIVE numbers AS (SELECT 1 AS n UNION ALL SELECT n + 1 FROM numbers WHERE n < 10)
SELECT CONCAT('Seed company ', n), 'http://fake-partner:9090', '/customers', 'id', 10080, TRUE,
       UTC_TIMESTAMP(6)
FROM numbers;

-- Number our connections 0 to 9, so we can share the rows between them
CREATE TEMPORARY TABLE seed_connection AS
SELECT id, ROW_NUMBER() OVER (ORDER BY id) - 1 AS place
FROM connection WHERE name LIKE 'Seed company %';

INSERT INTO field_mapping (connection_id, external_field, local_field, transform)
SELECT id, 'id', 'EXTERNAL_ID', 'NONE' FROM seed_connection;
INSERT INTO field_mapping (connection_id, external_field, local_field, transform)
SELECT id, 'full_name', 'NAME', 'TRIM' FROM seed_connection;

-- 100,000 records, 10,000 for each connection
INSERT INTO synced_record (connection_id, external_id, name, email, city, company, amount, updated_at)
WITH RECURSIVE numbers AS (SELECT 1 AS n UNION ALL SELECT n + 1 FROM numbers WHERE n < 100000)
SELECT c.id, CONCAT('S', n), CONCAT('Customer ', n), CONCAT('customer', n, '@example.com'),
       ELT(1 + n % 4, 'Chennai', 'Madurai', 'Salem', 'Coimbatore'),
       CONCAT('Company ', n % 50), n * 1.5, UTC_TIMESTAMP(6)
FROM numbers JOIN seed_connection c ON c.place = n % 10;

-- 100,000 runs, one every 5 minutes, going back about 347 days.
-- Every 19th run failed. Every 7th run has 2 bad records
INSERT INTO sync_run (connection_id, trigger_type, status, fetched, unchanged, failed,
                      last_error, started_at, finished_at, last_page, last_progress_at)
WITH RECURSIVE numbers AS (SELECT 1 AS n UNION ALL SELECT n + 1 FROM numbers WHERE n < 100000)
SELECT c.id,
       IF(n % 3 = 0, 'MANUAL', 'SCHEDULED'),
       IF(n % 19 = 0, 'FAILED', 'DONE'),
       100,
       IF(n % 7 = 0, 98, 100),
       IF(n % 7 = 0, 2, 0),
       IF(n % 19 = 0, 'The partner replied with 500', NULL),
       UTC_TIMESTAMP(6) - INTERVAL n * 5 MINUTE,
       UTC_TIMESTAMP(6) - INTERVAL n * 5 MINUTE + INTERVAL 30 SECOND,
       1,
       UTC_TIMESTAMP(6) - INTERVAL n * 5 MINUTE + INTERVAL 30 SECOND
FROM numbers JOIN seed_connection c ON c.place = n % 10;

-- 2 errors for each run that has bad records
INSERT INTO sync_error (run_id, external_id, message)
SELECT r.id, e.external_id, 'amount is not a number'
FROM sync_run r
JOIN seed_connection c ON c.id = r.connection_id
JOIN (SELECT 'S7' AS external_id UNION ALL SELECT 'S1007') e
WHERE r.failed = 2;

-- The dashboard shows when each connection was last synced
UPDATE connection
SET last_sync_at = (SELECT MAX(finished_at) FROM sync_run WHERE connection_id = connection.id)
WHERE name LIKE 'Seed company %';

ANALYZE TABLE synced_record, sync_run, sync_error;

SELECT (SELECT COUNT(*) FROM synced_record) AS records,
       (SELECT COUNT(*) FROM sync_run) AS runs,
       (SELECT COUNT(*) FROM sync_error) AS errors;
