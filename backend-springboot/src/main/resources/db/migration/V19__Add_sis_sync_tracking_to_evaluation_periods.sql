-- V17: Add SIS/Core synchronization status and ACK tracking fields to evaluation_periods (SRS §2.6.28 / BR-KCDRL-06)
ALTER TABLE evaluation_periods
    ADD COLUMN IF NOT EXISTS sis_sync_status VARCHAR(30),
    ADD COLUMN IF NOT EXISTS sis_sync_ack_code VARCHAR(120),
    ADD COLUMN IF NOT EXISTS sis_synced_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS sis_synced_records INTEGER,
    ADD COLUMN IF NOT EXISTS sis_sync_message TEXT;
