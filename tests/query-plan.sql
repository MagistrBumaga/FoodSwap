-- Temporary copy with 100,000 synthetic rows. No live listings are changed.
BEGIN;
CREATE TEMP TABLE benchmark AS
 SELECT i AS id, 'Район '||(i%100) AS district,'OPEN'::text AS status,
        current_date+5 AS expires_on,'Продукт '||i AS title
 FROM generate_series(1,100000) i;
ANALYZE benchmark;
EXPLAIN (ANALYZE,BUFFERS)
 SELECT * FROM benchmark WHERE status='OPEN' AND district='Район 15'
 AND expires_on>=current_date ORDER BY id DESC LIMIT 24;
CREATE INDEX bench_area_feed ON benchmark(district,id DESC) WHERE status='OPEN';
EXPLAIN (ANALYZE,BUFFERS)
 SELECT * FROM benchmark WHERE status='OPEN' AND district='Район 15'
 AND expires_on>=current_date ORDER BY id DESC LIMIT 24;
ROLLBACK;
