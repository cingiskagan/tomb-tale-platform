package com.tombtale.servicecommerce.config;

import org.springframework.amqp.listener.ConditionalRejectingErrorHandler;
import org.springframework.amqp.listener.FatalExceptionStrategy;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.boot.amqp.autoconfigure.RabbitListenerRetrySettingsCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * The names commerce publishes to and reads from. {@code infrastructure/rabbitmq/definitions.json} declares them,
 * with their bindings and dead-letter policies, and commerce declares nothing (ADR 0045).
 */
@Configuration
public class RabbitMQConfig {

    public static final String PLAYER_EVENTS_EXCHANGE = "player.events";
    public static final String PLAYER_CREATED_QUEUE = "commerce.player-created";
    public static final String PLAYER_CREATED_DLQ = PLAYER_CREATED_QUEUE + ".dlq";

    public static final String PURCHASE_EVENTS_EXCHANGE = "purchase.events";

    public static final String ITEM_EVENTS_EXCHANGE = "item.events";
    public static final String ITEM_GRANTED_QUEUE = "commerce.item-granted";
    public static final String ITEM_GRANTED_DLQ = ITEM_GRANTED_QUEUE + ".dlq";
    public static final String ITEM_GRANT_REJECTED_QUEUE = "commerce.item-grant-rejected";
    public static final String ITEM_GRANT_REJECTED_DLQ = ITEM_GRANT_REJECTED_QUEUE + ".dlq";

    /** A message that no retry can fix, such as one that does not convert, goes to the DLQ at once. */
    @Bean
    public RabbitListenerRetrySettingsCustomizer noRetryForFatalErrors() {
        FatalExceptionStrategy fatal = new ConditionalRejectingErrorHandler.DefaultExceptionStrategy();
        return settings -> settings.setExceptionPredicate(exception -> !fatal.isFatal(exception));
    }

    /** Reads the JSON body into the listener's parameter type, generics included. */
    @Bean
    public MessageConverter jsonMessageConverter() {
        return new JacksonJsonMessageConverter();
    }
}
