-- Run after requests have completed. First two queries must return zero rows.
SELECT listing_id, count(*) FROM (
 SELECT wanted AS listing_id FROM swaps WHERE state='ACCEPTED'
 UNION ALL
 SELECT offered FROM swaps WHERE state='ACCEPTED'
) r GROUP BY listing_id HAVING count(*)>1;
SELECT s.id FROM swaps s JOIN listings a ON s.wanted=a.id JOIN listings b ON s.offered=b.id
WHERE (s.state='ACCEPTED' AND (a.status<>'RESERVED' OR b.status<>'RESERVED'))
 OR (s.state='COMPLETED' AND (a.status<>'SWAPPED' OR b.status<>'SWAPPED'
 OR NOT s.sender_done OR NOT s.owner_done));
SELECT (SELECT count(*) FROM outbox) created,
 (SELECT count(*) FROM outbox WHERE sent_at IS NULL) waiting,
 (SELECT count(*) FROM inbox) consumed,
 (SELECT count(*) FROM event_history) history_rows,
 (SELECT count(*) FROM notifications) notifications;
SELECT tableoid::regclass AS partition_name, count(*) FROM event_history GROUP BY tableoid ORDER BY 1;
SELECT application_name,state,sync_state,pg_wal_lsn_diff(sent_lsn,replay_lsn) AS lag_bytes
 FROM pg_stat_replication;
