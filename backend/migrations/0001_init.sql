-- M4 Cloud Backend Initial Schema (D1 / SQLite)

CREATE TABLE IF NOT EXISTS cloud_deals (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  content_hash TEXT NOT NULL UNIQUE,
  platform TEXT NOT NULL,
  category TEXT NOT NULL,
  is_partner INTEGER NOT NULL DEFAULT 0,
  title TEXT NOT NULL,
  summary TEXT NOT NULL,
  url TEXT NOT NULL,
  image_url TEXT,
  min_price_label TEXT,
  min_price_hkd INTEGER,
  fare_tier_hint TEXT,
  promo_code TEXT,
  destination_iatas_json TEXT NOT NULL DEFAULT '[]',
  sale_start_epoch_ms INTEGER,
  sale_end_epoch_ms INTEGER,
  travel_window_text TEXT,
  published_at_epoch_ms INTEGER NOT NULL,
  created_at_epoch_ms INTEGER NOT NULL,
  updated_at_epoch_ms INTEGER NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_cloud_deals_updated
  ON cloud_deals (updated_at_epoch_ms DESC);

CREATE INDEX IF NOT EXISTS idx_cloud_deals_published
  ON cloud_deals (published_at_epoch_ms DESC);

CREATE INDEX IF NOT EXISTS idx_cloud_deals_partner_updated
  ON cloud_deals (is_partner, updated_at_epoch_ms DESC);

CREATE TABLE IF NOT EXISTS cloud_fare_cache (
  cache_key TEXT PRIMARY KEY,
  origin TEXT NOT NULL,
  destination TEXT NOT NULL,
  trip_type TEXT NOT NULL,
  depart_date TEXT NOT NULL,
  return_date TEXT,
  flight_number TEXT,
  currency TEXT NOT NULL,
  price_minor INTEGER NOT NULL,
  price REAL NOT NULL,
  booking_url TEXT,
  provider TEXT NOT NULL,
  fetched_at_epoch_ms INTEGER NOT NULL,
  expires_at_epoch_ms INTEGER NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_cloud_fare_cache_expires
  ON cloud_fare_cache (expires_at_epoch_ms);

CREATE TABLE IF NOT EXISTS cloud_quota_ledger (
  provider TEXT NOT NULL,
  month_key TEXT NOT NULL,
  used_count INTEGER NOT NULL DEFAULT 0,
  updated_at_epoch_ms INTEGER NOT NULL,
  PRIMARY KEY (provider, month_key)
);

CREATE TABLE IF NOT EXISTS cloud_sync_runs (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  trigger_type TEXT NOT NULL,
  started_at_epoch_ms INTEGER NOT NULL,
  finished_at_epoch_ms INTEGER,
  sources_checked INTEGER NOT NULL DEFAULT 0,
  sources_succeeded INTEGER NOT NULL DEFAULT 0,
  new_deals INTEGER NOT NULL DEFAULT 0,
  updated_deals INTEGER NOT NULL DEFAULT 0,
  errors_json TEXT NOT NULL DEFAULT '[]'
);

CREATE INDEX IF NOT EXISTS idx_cloud_sync_runs_started
  ON cloud_sync_runs (started_at_epoch_ms DESC);
