-- =============================================================================
-- V9__characters_last_report_number.sql — service-player
--
-- The number of the game server's last applied progress report (ADR 0043).
-- A report applies only with a higher number, so 0 lets the first one in.
-- =============================================================================

ALTER TABLE characters
    ADD COLUMN last_report_number bigint NOT NULL DEFAULT 0,
    ADD CONSTRAINT ck_characters_last_report_number CHECK (last_report_number >= 0);
