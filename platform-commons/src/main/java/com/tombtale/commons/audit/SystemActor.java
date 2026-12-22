package com.tombtale.commons.audit;

import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.preauth.PreAuthenticatedAuthenticationToken;

import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Identities for writers that are not people.
 *
 * <p>A row's {@code createdBy} normally holds a player's {@code publicId}.
 * Some rows have no human behind them — an event consumer, a scheduled job —
 * and those write as one of these instead of leaving the column null.
 *
 * <p>The values are hardcoded, so an audit row means the same thing in every
 * environment; ids generated per environment would not compare. They are
 * zero-padded so that a UUID belonging to a service is obvious next to the
 * random one belonging to a player.
 */
public enum SystemActor {

    /** service-commerce applying a player event it consumed from the broker. */
    COMMERCE_PLAYER_EVENT_CONSUMER("00000000-0000-0000-0000-0000000000c1"),

    /** service-commerce marking its outbox rows published once the broker confirms them. */
    COMMERCE_OUTBOX_PUBLISHER("00000000-0000-0000-0000-0000000000c2"),

    /** service-commerce applying inventory's item grant to a purchase. */
    COMMERCE_ITEM_EVENT_CONSUMER("00000000-0000-0000-0000-0000000000c3"),

    /** service-inventory turning a consumed purchase event into an item grant. */
    INVENTORY_PURCHASE_EVENT_CONSUMER("00000000-0000-0000-0000-0000000000d1"),

    /** service-inventory creating a new character's inventory from a consumed player event. */
    INVENTORY_PLAYER_EVENT_CONSUMER("00000000-0000-0000-0000-0000000000d2"),

    /** service-inventory marking its outbox rows published once the broker confirms them. */
    INVENTORY_OUTBOX_PUBLISHER("00000000-0000-0000-0000-0000000000d3"),

    /** service-inventory applying a character's levels it consumed from service-player. */
    INVENTORY_LEVELS_EVENT_CONSUMER("00000000-0000-0000-0000-0000000000d4"),

    /** service-inventory giving a character a drop it consumed from the game server. */
    INVENTORY_DROP_CONSUMER("00000000-0000-0000-0000-0000000000d5"),

    /** service-player marking its outbox rows published once the broker confirms them. */
    PLAYER_OUTBOX_PUBLISHER("00000000-0000-0000-0000-0000000000b1"),

    /** service-player applying a progress report it consumed from the game server. */
    PLAYER_PROGRESS_REPORT_CONSUMER("00000000-0000-0000-0000-0000000000b2"),

    /** The game server, writing through its service account. */
    GAME_SERVER("00000000-0000-0000-0000-0000000000f1");

    private final UUID id;

    SystemActor(String id) {
        this.id = UUID.fromString(id);
    }

    /**
     * The fixed identifier this actor writes as.
     *
     * @return the actor's UUID
     */
    public UUID actorId() {
        return id;
    }

    /**
     * Runs the work as this actor, so every row it writes names this actor, then restores the caller's context.
     * Start the work's transaction inside it: Hibernate asks for the author when the transaction commits.
     *
     * @param work the writes to run
     * @param <T>  what the work returns
     * @return what the work returned
     */
    public <T> T run(Supplier<T> work) {
        SecurityContext previous = SecurityContextHolder.getContext();
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(new PreAuthenticatedAuthenticationToken(this, null, List.of()));
        SecurityContextHolder.setContext(context);

        try {
            return work.get();
        } finally {
            SecurityContextHolder.setContext(previous);
        }
    }
}
