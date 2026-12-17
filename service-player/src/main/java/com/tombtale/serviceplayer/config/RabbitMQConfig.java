package com.tombtale.serviceplayer.config;

import com.tombtale.serviceplayer.dto.event.ProgressReportedPayload;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.ExchangeBuilder;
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
 * {@code player.events}, for {@code player.created} and {@code character.levels-changed}, and the queue for the game
 * server's progress reports, with its DLQ. Only {@code infrastructure/rabbitmq/definitions.json} declares the event exchanges.
 */
@Configuration
public class RabbitMQConfig {

    public static final String PLAYER_EVENTS_EXCHANGE = "player.events";

    public static final String GAME_EVENTS_EXCHANGE = "game.events";
    public static final String PROGRESS_REPORTED_QUEUE = "player.progress-reported";
    public static final String PROGRESS_REPORTED_DLQ = PROGRESS_REPORTED_QUEUE + ".dlq";

    public static final String DEAD_LETTER_EXCHANGE = "player.dead-letters";

    /**
     * Where service-player's queues send what they reject. A queue that names the default exchange instead needs write
     * access to it, and that access reaches every queue.
     */
    @Bean
    public DirectExchange deadLetterExchange() {
        return new DirectExchange(DEAD_LETTER_EXCHANGE, true, false);
    }

    /** Where the outbox publisher sends player events. */
    @Bean
    public TopicExchange playerEventsExchange() {
        return ExchangeBuilder.topicExchange(PLAYER_EVENTS_EXCHANGE).suppressDeclaration().build();
    }

    /** Where the game server publishes. */
    @Bean
    public TopicExchange gameEventsExchange() {
        return ExchangeBuilder.topicExchange(GAME_EVENTS_EXCHANGE).suppressDeclaration().build();
    }

    /** A rejected message goes through the dead-letter exchange, keyed by the DLQ's name, to the DLQ. */
    @Bean
    public Queue progressReportedQueue() {
        return QueueBuilder.durable(PROGRESS_REPORTED_QUEUE)
                .deadLetterExchange(DEAD_LETTER_EXCHANGE)
                .deadLetterRoutingKey(PROGRESS_REPORTED_DLQ)
                .build();
    }

    @Bean
    public Queue progressReportedDeadLetterQueue() {
        return QueueBuilder.durable(PROGRESS_REPORTED_DLQ).build();
    }

    @Bean
    public Binding progressReportedDeadLetterBinding(Queue progressReportedDeadLetterQueue, DirectExchange deadLetterExchange) {
        return BindingBuilder.bind(progressReportedDeadLetterQueue).to(deadLetterExchange).with(PROGRESS_REPORTED_DLQ);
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
