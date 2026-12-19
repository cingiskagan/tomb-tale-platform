-- =============================================================================
-- V19__character_levels.sql — service-inventory
--
-- A character's inventory keeps a copy of its levels from service-player, for
-- the equip check (docs/design/stat-skill-system.md, Section 13.2).
--
-- weapon_levels maps a weapon type's code to its level, and a missing code
-- means level 1. levels_version is the version of the last event applied.
--
-- The local database starts over, so nothing is backfilled.
-- =============================================================================

ALTER TABLE character_inventories
    ADD COLUMN weapon_levels   jsonb   NOT NULL DEFAULT '{}'::jsonb,
    ADD COLUMN character_level integer NOT NULL DEFAULT 1,
    ADD COLUMN levels_version  bigint  NOT NULL DEFAULT 0,
    ADD CONSTRAINT ck_character_inventories_character_level CHECK (character_level >= 1);
