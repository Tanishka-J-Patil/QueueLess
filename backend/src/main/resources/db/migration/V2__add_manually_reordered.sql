ALTER TABLE queue_entries
    ADD COLUMN manually_reordered BOOLEAN NOT NULL DEFAULT FALSE AFTER completed_time;
