package com.tombtale.serviceplayer.config;

import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.listener.ConditionalRejectingErrorHandler;
import org.springframework.amqp.listener.FatalExceptionStrategy;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.boot.amqp.autoconfigure.RabbitListenerRetrySettingsCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * The names service-player publishes to and reads from. {@code infrastructure/rabbitmq/definitions.json} declares
 * them, with their bindings and dead-letter policies, and service-player declares nothing (ADR 0045).
 */
@Configuration
public class RabbitMQConfig {

    public static final String PLAYER_EVENTS_EXCHANGE = "player.events";

    public static final String GAME_EVENTS_EXCHANGE = "game.events";
    public static final String PROGRESS_REPORTED_QUEUE = "player.progress-reported";
    public static final String PROGRESS_REPORTED_DLQ = PROGRESS_REPORTED_QUEUE + ".dlq";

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

    /**
     * Use Jackson for JSON serialization of messages.
     * This allows us to send POJOs directly and have them auto-serialized.
     */
    @Bean
    public MessageConverter jsonMessageConverter() {
        return new JacksonJsonMessageConverter();
    }
}
