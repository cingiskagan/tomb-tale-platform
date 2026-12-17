-- =============================================================================
-- V11__characters_progress_version.sql — service-player
--
-- Rises at every applied report and admin edit, under the character's lock,
-- so character.levels-changed carries versions in commit order.
-- =============================================================================

ALTER TABLE characters
    ADD COLUMN progress_version bigint NOT NULL DEFAULT 0,
    ADD CONSTRAINT ck_characters_progress_version CHECK (progress_version >= 0);
