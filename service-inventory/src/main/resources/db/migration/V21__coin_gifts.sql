-- =============================================================================
-- V21__coin_gifts.sql — service-inventory
--
-- A purchase whose code game-rules.coin-gifts names pays coins, under the
-- purchase's id, so a redelivered purchase finds the first payment (ADR 0046).
-- =============================================================================

ALTER TABLE coin_history
    DROP CONSTRAINT ck_coin_history_reason,
    ADD CONSTRAINT ck_coin_history_reason CHECK (reason IN ('STARTING_COINS', 'DEALER_BUY', 'DEALER_SELL', 'GIFT'));
