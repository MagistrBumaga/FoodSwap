BEGIN;
CREATE TABLE members(
 id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
 name varchar(50) NOT NULL, email varchar(150) UNIQUE NOT NULL,
 password_hash text NOT NULL, district varchar(50) NOT NULL
);
CREATE TABLE sessions(
 token_hash text PRIMARY KEY, member_id bigint NOT NULL REFERENCES members,
 expires_at timestamptz NOT NULL DEFAULT now()+interval '24 hours'
);
CREATE TABLE listings(
 id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
 owner_id bigint NOT NULL REFERENCES members, title varchar(80) NOT NULL,
 icon varchar(20) NOT NULL, amount varchar(40) NOT NULL, desired varchar(120) NOT NULL,
 district varchar(50) NOT NULL, expires_on date NOT NULL,
 status text NOT NULL DEFAULT 'OPEN' CHECK(status IN ('OPEN','RESERVED','SWAPPED','REMOVED')),
 created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX listing_area_feed ON listings(district,id DESC) WHERE status='OPEN';
CREATE INDEX owned_items ON listings(owner_id,id DESC);
CREATE TABLE swaps(
 id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
 wanted bigint NOT NULL REFERENCES listings, offered bigint NOT NULL REFERENCES listings,
 note varchar(250) NOT NULL, state text NOT NULL DEFAULT 'PENDING'
 CHECK(state IN ('PENDING','ACCEPTED','DECLINED','CANCELLED','COMPLETED')),
 owner_done boolean NOT NULL DEFAULT false, sender_done boolean NOT NULL DEFAULT false,
 version int NOT NULL DEFAULT 1, created_at timestamptz NOT NULL DEFAULT now(),
 CHECK(wanted<>offered)
);
CREATE UNIQUE INDEX active_pair ON swaps(least(wanted,offered),greatest(wanted,offered))
 WHERE state IN ('PENDING','ACCEPTED');
CREATE INDEX by_wanted ON swaps(wanted,state);
CREATE INDEX by_offered ON swaps(offered,state);
CREATE TABLE outbox(
 seq bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY, event_id uuid UNIQUE NOT NULL,
 swap_id bigint NOT NULL REFERENCES swaps, version int NOT NULL, payload jsonb NOT NULL,
 sent_at timestamptz, created_at timestamptz DEFAULT now(), UNIQUE(swap_id,version)
);
CREATE INDEX unsent ON outbox(seq) WHERE sent_at IS NULL;
-- Deduplication and delivery to both participants are committed together.
CREATE TABLE inbox(event_id uuid PRIMARY KEY, received_at timestamptz DEFAULT now());
CREATE TABLE notifications(
 id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY, member_id bigint NOT NULL REFERENCES members,
 swap_id bigint NOT NULL REFERENCES swaps, kind text NOT NULL, version int NOT NULL,
 created_at timestamptz DEFAULT now(), UNIQUE(member_id,swap_id,version)
);
CREATE INDEX by_recipient ON notifications(member_id,id DESC);
CREATE TABLE event_history(
 swap_id bigint NOT NULL, version int NOT NULL, payload jsonb NOT NULL, recorded_at timestamptz DEFAULT now(),
 PRIMARY KEY(swap_id,version)
) PARTITION BY HASH(swap_id);
DO $$ BEGIN
 FOR i IN 0..3 LOOP
 EXECUTE format('CREATE TABLE history_%s PARTITION OF event_history FOR VALUES WITH (modulus 4,remainder %s)',i,i);
 END LOOP;
END $$;
COMMIT;
