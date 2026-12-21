package com.tombtale.serviceinventory.config;

import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.listener.ConditionalRejectingErrorHandler;
import org.springframework.amqp.listener.FatalExceptionStrategy;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.boot.amqp.autoconfigure.RabbitListenerRetrySettingsCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * The names inventory publishes to and reads from. {@code infrastructure/rabbitmq/definitions.json} declares them,
 * with their bindings and dead-letter policies, and inventory declares nothing (ADR 0045).
 */
@Configuration
public class RabbitMQConfig {

    private static final String DLQ_SUFFIX = ".dlq";

    public static final String PLAYER_EVENTS_EXCHANGE = "player.events";
    public static final String PLAYER_CREATED_QUEUE = "inventory.player-created";
    public static final String PLAYER_CREATED_DLQ = PLAYER_CREATED_QUEUE + DLQ_SUFFIX;

    public static final String CHARACTER_LEVELS_QUEUE = "inventory.character-levels-changed";
    public static final String CHARACTER_LEVELS_DLQ = CHARACTER_LEVELS_QUEUE + DLQ_SUFFIX;

    public static final String PURCHASE_EVENTS_EXCHANGE = "purchase.events";
    public static final String PURCHASE_CREATED_QUEUE = "inventory.purchase-created";
    public static final String PURCHASE_CREATED_DLQ = PURCHASE_CREATED_QUEUE + DLQ_SUFFIX;

    public static final String GAME_EVENTS_EXCHANGE = "game.events";
    public static final String DROP_COLLECTED_QUEUE = "inventory.drop-collected";
    public static final String DROP_COLLECTED_DLQ = DROP_COLLECTED_QUEUE + DLQ_SUFFIX;

    public static final String ITEM_EVENTS_EXCHANGE = "item.events";

    /**
     * A message that no retry can fix goes to the DLQ at once: one that does not convert, or one the consumer
     * refuses with {@link AmqpRejectAndDontRequeueException}.
     */
    @Bean
    public RabbitListenerRetrySettingsCustomizer noRetryForFatalErrors() {
        FatalExceptionStrategy fatal = new ConditionalRejectingErrorHandler.DefaultExceptionStrategy();
        return settings -> settings.setExceptionPredicate(exception -> !fatal.isFatal(exception)
                && !(exception.getCause() instanceof AmqpRejectAndDontRequeueException));
    }

    /** Reads the JSON body into the listener's parameter type, generics included. */
    @Bean
    public MessageConverter jsonMessageConverter() {
        return new JacksonJsonMessageConverter();
    }
}
