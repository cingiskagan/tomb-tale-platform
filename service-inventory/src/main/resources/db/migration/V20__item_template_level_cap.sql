-- =============================================================================
-- V20__item_template_level_cap.sql — service-inventory
--
-- A template's minimum level is at most 100. Bonus lines scale with it, so
-- their totals fit an integer. The request DTOs check the same cap.
-- =============================================================================

ALTER TABLE item_templates
    DROP CONSTRAINT ck_item_templates_min_level,
    ADD CONSTRAINT ck_item_templates_min_level CHECK (min_level BETWEEN 1 AND 100);
