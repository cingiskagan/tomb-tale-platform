package com.tombtale.serviceaudit.config;

import com.tombtale.serviceaudit.exception.UnlistedEventException;
import org.springframework.amqp.listener.ConditionalRejectingErrorHandler;
import org.springframework.amqp.listener.FatalExceptionStrategy;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.boot.amqp.autoconfigure.RabbitListenerRetrySettingsCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * The names audit reads from. {@code infrastructure/rabbitmq/definitions.json} declares them, and binds audit's queue
 * to every key on the three service exchanges, so their {@code *.unrouted} queues stay empty (ADR 0029, 0045).
 */
@Configuration
public class RabbitMQConfig {

    public static final String PLAYER_EVENTS_EXCHANGE = "player.events";
    public static final String PURCHASE_EVENTS_EXCHANGE = "purchase.events";
    public static final String ITEM_EVENTS_EXCHANGE = "item.events";

    public static final String EVENTS_QUEUE = "audit.events";
    public static final String EVENTS_DLQ = EVENTS_QUEUE + ".dlq";

    /** A message that no retry can fix goes to the DLQ at once: one that does not convert, or one with no allow-list. */
    @Bean
    public RabbitListenerRetrySettingsCustomizer noRetryForFatalErrors() {
        FatalExceptionStrategy fatal = new ConditionalRejectingErrorHandler.DefaultExceptionStrategy() {
            @Override
            protected boolean isUserCauseFatal(Throwable cause) {
                return cause instanceof UnlistedEventException;
            }
        };
        return settings -> settings.setExceptionPredicate(exception -> !fatal.isFatal(exception));
    }

    /** Reads the JSON body into the listener's parameter type. */
    @Bean
    public MessageConverter jsonMessageConverter() {
        return new JacksonJsonMessageConverter();
    }
}
