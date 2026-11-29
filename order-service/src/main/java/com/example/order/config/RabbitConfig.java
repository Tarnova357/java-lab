package com.example.order.config;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitConfig {

    public static final String EXCHANGE_NAME = "asset-hub.events";

    public static final String STORAGE_STATUS_CHANGED_QUEUE = "order.storage-status-changed.queue";

    public static final String ROUTING_ORDER_CREATED = "order.created";
    public static final String ROUTING_ORDER_CANCELLED = "order.cancelled";
    public static final String ROUTING_STORAGE_STATUS_CHANGED = "storage.status.changed";

    @Bean
    public TopicExchange eventsExchange() {
        return new TopicExchange(EXCHANGE_NAME, true, false);
    }

    @Bean
    public Queue storageStatusChangedQueue() {
        return QueueBuilder.durable(STORAGE_STATUS_CHANGED_QUEUE).build();
    }

    @Bean
    public Binding storageStatusChangedBinding(Queue storageStatusChangedQueue, TopicExchange eventsExchange) {
        return BindingBuilder.bind(storageStatusChangedQueue).to(eventsExchange).with(ROUTING_STORAGE_STATUS_CHANGED);
    }

    @Bean
    public MessageConverter jsonMessageConverter() {
        return new JacksonJsonMessageConverter();
    }
}