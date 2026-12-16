package com.tombtale.serviceplayer.config;

import com.tombtale.serviceplayer.dto.event.ProgressReportedPayload;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.listener.ConditionalRejectingErrorHandler;
import org.springframework.amqp.listener.FatalExceptionStrategy;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.boot.amqp.autoconfigure.RabbitListenerRetrySettingsCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * RabbitMQ configuration for the Player Service.
 * <p>
 * Declares the player events topic exchange, whose routing keys are {@code player.created} and
 * {@code character.levels-changed}, and service-player's queue for the game server's progress reports on
 * {@code game.events}, with its DLQ.
 */
@Configuration
public class RabbitMQConfig {

    public static final String PLAYER_EVENTS_EXCHANGE = "player.events";

    public static final String GAME_EVENTS_EXCHANGE = "game.events";
    public static final String PROGRESS_REPORTED_QUEUE = "player.progress-reported";
    public static final String PROGRESS_REPORTED_DLQ = PROGRESS_REPORTED_QUEUE + ".dlq";

    /**
     * Topic exchange for player-related events.
     * Topic exchanges route messages to queues based on routing key patterns,
     * e.g., "player.#" matches all player events.
     */
    @Bean
    public TopicExchange playerEventsExchange() {
        // durable=true: survives broker restart
        // autoDelete=false: not deleted when no queues are bound
        return new TopicExchange(PLAYER_EVENTS_EXCHANGE, true, false);
    }

    /** Where the game server publishes. Declared with the same arguments as definitions.json, or the broker refuses it. */
    @Bean
    public TopicExchange gameEventsExchange() {
        return new TopicExchange(GAME_EVENTS_EXCHANGE, true, false);
    }

    /** A rejected message goes through the default exchange, which routes by queue name, to the DLQ. */
    @Bean
    public Queue progressReportedQueue() {
        return QueueBuilder.durable(PROGRESS_REPORTED_QUEUE)
                .deadLetterExchange("")
                .deadLetterRoutingKey(PROGRESS_REPORTED_DLQ)
                .build();
    }

    @Bean
    public Queue progressReportedDeadLetterQueue() {
        return QueueBuilder.durable(PROGRESS_REPORTED_DLQ).build();
    }

    @Bean
    public Binding progressReportedBinding(Queue progressReportedQueue, TopicExchange gameEventsExchange) {
        return BindingBuilder.bind(progressReportedQueue).to(gameEventsExchange).with(ProgressReportedPayload.EVENT_TYPE);
    }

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
