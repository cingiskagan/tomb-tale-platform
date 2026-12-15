-- =============================================================================
-- V18__tiered_set_bonuses.sql — service-inventory
--
-- A set adds a bonus at 2, 3 and 4 worn pieces, each on top of the ones below
-- it, in place of one bonus for the full set
-- (docs/design/stat-skill-system.md, Section 13.2).
--
-- The local database starts over, so the full-set bonus is dropped, not moved.
-- =============================================================================

ALTER TABLE item_sets
    DROP COLUMN bonus,
    ADD COLUMN two_piece_bonus   jsonb NOT NULL,
    ADD COLUMN three_piece_bonus jsonb NOT NULL,
    ADD COLUMN four_piece_bonus  jsonb NOT NULL;
