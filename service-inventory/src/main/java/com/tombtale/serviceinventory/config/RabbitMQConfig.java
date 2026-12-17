package com.tombtale.serviceinventory.config;

import com.tombtale.serviceinventory.dto.event.PlayerCreatedPayload;
import com.tombtale.serviceinventory.dto.event.PurchaseCreatedPayload;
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
 * Inventory's queues on service-player's and commerce's exchanges, each with a DLQ, and the exchange inventory sends
 * item grants to. Only {@code infrastructure/rabbitmq/definitions.json} declares the event exchanges.
 */
@Configuration
@SuppressWarnings("PMD.TooManyMethods") // one bean per broker object, and each queue brings four
public class RabbitMQConfig {

    public static final String PLAYER_EVENTS_EXCHANGE = "player.events";
    public static final String PLAYER_CREATED_QUEUE = "inventory.player-created";
    public static final String PLAYER_CREATED_DLQ = PLAYER_CREATED_QUEUE + ".dlq";

    public static final String PURCHASE_EVENTS_EXCHANGE = "purchase.events";
    public static final String PURCHASE_CREATED_QUEUE = "inventory.purchase-created";
    public static final String PURCHASE_CREATED_DLQ = PURCHASE_CREATED_QUEUE + ".dlq";

    public static final String ITEM_EVENTS_EXCHANGE = "item.events";

    public static final String DEAD_LETTER_EXCHANGE = "inventory.dead-letters";

    /**
     * Where inventory's queues send what they reject. A queue that names the default exchange instead needs write access
     * to it, and that access reaches every queue.
     */
    @Bean
    public DirectExchange deadLetterExchange() {
        return new DirectExchange(DEAD_LETTER_EXCHANGE, true, false);
    }

    /** Inventory only binds to it. */
    @Bean
    public TopicExchange playerEventsExchange() {
        return ExchangeBuilder.topicExchange(PLAYER_EVENTS_EXCHANGE).suppressDeclaration().build();
    }

    /** A rejected message goes through the dead-letter exchange, keyed by the DLQ's name, to the DLQ. */
    @Bean
    public Queue playerCreatedQueue() {
        return QueueBuilder.durable(PLAYER_CREATED_QUEUE)
                .deadLetterExchange(DEAD_LETTER_EXCHANGE)
                .deadLetterRoutingKey(PLAYER_CREATED_DLQ)
                .build();
    }

    @Bean
    public Queue playerCreatedDeadLetterQueue() {
        return QueueBuilder.durable(PLAYER_CREATED_DLQ).build();
    }

    @Bean
    public Binding playerCreatedDeadLetterBinding(Queue playerCreatedDeadLetterQueue, DirectExchange deadLetterExchange) {
        return BindingBuilder.bind(playerCreatedDeadLetterQueue).to(deadLetterExchange).with(PLAYER_CREATED_DLQ);
    }

    @Bean
    public Binding playerCreatedBinding(Queue playerCreatedQueue, TopicExchange playerEventsExchange) {
        return BindingBuilder.bind(playerCreatedQueue).to(playerEventsExchange).with(PlayerCreatedPayload.EVENT_TYPE);
    }

    /** Inventory only binds to it. */
    @Bean
    public TopicExchange purchaseEventsExchange() {
        return ExchangeBuilder.topicExchange(PURCHASE_EVENTS_EXCHANGE).suppressDeclaration().build();
    }

    /** A rejected message goes through the dead-letter exchange, keyed by the DLQ's name, to the DLQ. */
    @Bean
    public Queue purchaseCreatedQueue() {
        return QueueBuilder.durable(PURCHASE_CREATED_QUEUE)
                .deadLetterExchange(DEAD_LETTER_EXCHANGE)
                .deadLetterRoutingKey(PURCHASE_CREATED_DLQ)
                .build();
    }

    @Bean
    public Queue purchaseCreatedDeadLetterQueue() {
        return QueueBuilder.durable(PURCHASE_CREATED_DLQ).build();
    }

    @Bean
    public Binding purchaseCreatedDeadLetterBinding(Queue purchaseCreatedDeadLetterQueue, DirectExchange deadLetterExchange) {
        return BindingBuilder.bind(purchaseCreatedDeadLetterQueue).to(deadLetterExchange).with(PURCHASE_CREATED_DLQ);
    }

    @Bean
    public Binding purchaseCreatedBinding(Queue purchaseCreatedQueue, TopicExchange purchaseEventsExchange) {
        return BindingBuilder.bind(purchaseCreatedQueue).to(purchaseEventsExchange).with(PurchaseCreatedPayload.EVENT_TYPE);
    }

    /** Where inventory sends its item grants. */
    @Bean
    public TopicExchange itemEventsExchange() {
        return ExchangeBuilder.topicExchange(ITEM_EVENTS_EXCHANGE).suppressDeclaration().build();
    }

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
