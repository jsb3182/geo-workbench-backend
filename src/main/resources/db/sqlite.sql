CREATE TABLE IF NOT EXISTS geo_events (
    id text PRIMARY KEY,
    kind text NOT NULL,
    body text NOT NULL,
    created_at timestamp DEFAULT CURRENT_TIMESTAMP
);
