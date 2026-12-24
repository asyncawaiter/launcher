-- Notes, checklists and richer schedules. Adds columns only; no existing row is rewritten.
-- Run this BEFORE deploying the matching worker. The worker from before it works on both tables.
-- SQLite has no ADD COLUMN IF NOT EXISTS, so a second run fails with "duplicate column name" and
-- changes nothing.
ALTER TABLE jots ADD COLUMN note TEXT;
ALTER TABLE jots ADD COLUMN checklist TEXT;
ALTER TABLE jots ADD COLUMN end_at INTEGER;
ALTER TABLE jots ADD COLUMN all_day INTEGER NOT NULL DEFAULT 0;
ALTER TABLE jots ADD COLUMN remind_before_min INTEGER NOT NULL DEFAULT 0;
ALTER TABLE jots ADD COLUMN repeat_rule TEXT;
ALTER TABLE jots ADD COLUMN snoozed_until INTEGER;
