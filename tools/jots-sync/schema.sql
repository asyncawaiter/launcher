CREATE TABLE IF NOT EXISTS jots (
  id TEXT PRIMARY KEY,
  text TEXT NOT NULL,
  created_at INTEGER NOT NULL,
  updated_at INTEGER NOT NULL,
  bucket TEXT NOT NULL DEFAULT 'Now',
  pinned INTEGER NOT NULL DEFAULT 0,
  due_at INTEGER,
  alert_tier TEXT NOT NULL DEFAULT 'Passive',
  completed_at INTEGER,
  snooze_count INTEGER NOT NULL DEFAULT 0,
  source_city TEXT,
  source_zone_id TEXT,
  archived_at INTEGER,
  deleted_at INTEGER,
  origin TEXT NOT NULL DEFAULT 'phone',
  note TEXT,
  checklist TEXT, -- JSON: [{"id","text","done"}]
  end_at INTEGER,
  all_day INTEGER NOT NULL DEFAULT 0,
  remind_before_min INTEGER NOT NULL DEFAULT 0,
  repeat_rule TEXT, -- JSON: {"unit","interval","weekdays","monthDay"}
  snoozed_until INTEGER
);

CREATE INDEX IF NOT EXISTS idx_jots_updated_at ON jots(updated_at);
CREATE INDEX IF NOT EXISTS idx_jots_due_at ON jots(due_at);

CREATE TABLE IF NOT EXISTS devices (
  device_id TEXT PRIMARY KEY,
  fcm_token TEXT NOT NULL,
  platform TEXT NOT NULL DEFAULT 'android',
  updated_at INTEGER NOT NULL
);
