-- =============================================================================
-- V10__characters_loadout.sql — service-player
--
-- A character's two passive slots and its free slot, each a code or empty.
-- The two passives differ when both are set.
-- =============================================================================

ALTER TABLE characters
    ADD COLUMN first_passive  varchar(64),
    ADD COLUMN second_passive varchar(64),
    ADD COLUMN free_slot      varchar(64),
    ADD CONSTRAINT ck_characters_first_passive CHECK (first_passive ~ '^[A-Z][A-Z0-9_]{0,63}$'),
    ADD CONSTRAINT ck_characters_second_passive CHECK (second_passive ~ '^[A-Z][A-Z0-9_]{0,63}$'),
    ADD CONSTRAINT ck_characters_free_slot CHECK (free_slot ~ '^[A-Z][A-Z0-9_]{0,63}$'),
    ADD CONSTRAINT ck_characters_passives_differ CHECK (first_passive <> second_passive);
