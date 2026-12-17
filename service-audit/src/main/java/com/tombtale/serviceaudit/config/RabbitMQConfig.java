package com.tombtale.serviceaudit.config;

import com.tombtale.serviceaudit.exception.UnlistedEventException;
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
 * One queue bound to every producer's exchange with every key, so the {@code *.unrouted} queues stay empty, and a DLQ.
 * Only {@code infrastructure/rabbitmq/definitions.json} declares the event exchanges.
 */
@Configuration
@SuppressWarnings("PMD.TooManyMethods") // one bean per broker object
public class RabbitMQConfig {

    public static final String PLAYER_EVENTS_EXCHANGE = "player.events";
    public static final String PURCHASE_EVENTS_EXCHANGE = "purchase.events";
    public static final String ITEM_EVENTS_EXCHANGE = "item.events";

    public static final String EVENTS_QUEUE = "audit.events";
    public static final String EVENTS_DLQ = EVENTS_QUEUE + ".dlq";

    public static final String DEAD_LETTER_EXCHANGE = "audit.dead-letters";

    private static final String EVERY_EVENT = "#";

    /**
     * Where audit's queues send what they reject. A queue that names the default exchange instead needs write access to
     * it, and that access reaches every queue.
     */
    @Bean
    public DirectExchange deadLetterExchange() {
        return new DirectExchange(DEAD_LETTER_EXCHANGE, true, false);
    }

    /** Audit only binds to these. */
    @Bean
    public TopicExchange playerEventsExchange() {
        return ExchangeBuilder.topicExchange(PLAYER_EVENTS_EXCHANGE).suppressDeclaration().build();
    }

    @Bean
    public TopicExchange purchaseEventsExchange() {
        return ExchangeBuilder.topicExchange(PURCHASE_EVENTS_EXCHANGE).suppressDeclaration().build();
    }

    @Bean
    public TopicExchange itemEventsExchange() {
        return ExchangeBuilder.topicExchange(ITEM_EVENTS_EXCHANGE).suppressDeclaration().build();
    }

    /** A rejected message goes through the dead-letter exchange, keyed by the DLQ's name, to the DLQ. */
    @Bean
    public Queue eventsQueue() {
        return QueueBuilder.durable(EVENTS_QUEUE)
                .deadLetterExchange(DEAD_LETTER_EXCHANGE)
                .deadLetterRoutingKey(EVENTS_DLQ)
                .build();
    }

    @Bean
    public Queue eventsDeadLetterQueue() {
        return QueueBuilder.durable(EVENTS_DLQ).build();
    }

    @Bean
    public Binding eventsDeadLetterBinding(Queue eventsDeadLetterQueue, DirectExchange deadLetterExchange) {
        return BindingBuilder.bind(eventsDeadLetterQueue).to(deadLetterExchange).with(EVENTS_DLQ);
    }

    @Bean
    public Binding playerEventsBinding(Queue eventsQueue, TopicExchange playerEventsExchange) {
        return BindingBuilder.bind(eventsQueue).to(playerEventsExchange).with(EVERY_EVENT);
    }

    @Bean
    public Binding purchaseEventsBinding(Queue eventsQueue, TopicExchange purchaseEventsExchange) {
        return BindingBuilder.bind(eventsQueue).to(purchaseEventsExchange).with(EVERY_EVENT);
    }

    @Bean
    public Binding itemEventsBinding(Queue eventsQueue, TopicExchange itemEventsExchange) {
        return BindingBuilder.bind(eventsQueue).to(itemEventsExchange).with(EVERY_EVENT);
    }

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
