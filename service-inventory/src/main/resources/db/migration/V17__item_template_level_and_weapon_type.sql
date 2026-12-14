-- =============================================================================
-- V17__item_template_level_and_weapon_type.sql — service-inventory
--
-- A template gets a minimum level, which is also its item level, and a weapon
-- template its weapon type (docs/design/stat-skill-system.md, Section 13.2).
--
-- The local database starts over, so the new columns take no default.
-- =============================================================================

ALTER TABLE item_templates
    ADD COLUMN min_level   integer NOT NULL,
    ADD COLUMN weapon_type varchar(30),
    ADD CONSTRAINT ck_item_templates_min_level CHECK (min_level >= 1),
    ADD CONSTRAINT ck_item_templates_weapon_type CHECK (weapon_type IS NOT DISTINCT FROM
        CASE item_type
            WHEN 'ONE_HANDED_WEAPON' THEN 'ONE_HANDED_MELEE'
            WHEN 'TWO_HANDED_WEAPON' THEN 'STAFF'
        END);
