package com.inventory.config;

import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

// Queue ki definition dono services mein SAME honi chahiye, warna PRECONDITION_FAILED aayega
@Configuration
public class RabbitConfig {

    public static final String ORDER_INTENT = "order-intent";
    public static final String ORDER_INTENT_DLQ = "order-intent.dlq";

    @Bean
    public Queue orderIntentQueue() {
        return QueueBuilder.durable(ORDER_INTENT)
                .deadLetterExchange("")
                .deadLetterRoutingKey(ORDER_INTENT_DLQ)
                .build();
    }

    @Bean
    public Queue orderIntentDlq() {
        return QueueBuilder.durable(ORDER_INTENT_DLQ).build();
    }

    @Bean
    public MessageConverter jsonMessageConverter() {
        return new JacksonJsonMessageConverter();
    }
}
