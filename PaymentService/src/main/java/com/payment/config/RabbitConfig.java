package com.payment.config;

import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

// Queue ki definition dono services mein SAME honi chahiye, warna PRECONDITION_FAILED aayega
@Configuration
public class RabbitConfig {

    public static final String ORDER_ACKNOWLEDGED = "order-acknowledged";
    public static final String ORDER_ACKNOWLEDGED_DLQ = "order-acknowledged.dlq";
    public static final String PAYMENT_CONFIRMED = "payment-confirmed";
    public static final String PAYMENT_CONFIRMED_DLQ = "payment-confirmed.dlq";

    @Bean
    public Queue orderAcknowledgedQueue() {
        return QueueBuilder.durable(ORDER_ACKNOWLEDGED)
                .deadLetterExchange("")
                .deadLetterRoutingKey(ORDER_ACKNOWLEDGED_DLQ)
                .build();
    }

    @Bean
    public Queue orderAcknowledgedDlq() {
        return QueueBuilder.durable(ORDER_ACKNOWLEDGED_DLQ).build();
    }

    @Bean
    public MessageConverter rabbitJsonMessageConverter() {
        return new JacksonJsonMessageConverter();
    }

    @Bean
    public Queue paymentConfirmedQueue() {
        return QueueBuilder.durable(PAYMENT_CONFIRMED)
                .deadLetterExchange("")
                .deadLetterRoutingKey(PAYMENT_CONFIRMED_DLQ)
                .build();
    }

    @Bean
    public Queue paymentConfirmedDlq() {
        return QueueBuilder.durable(PAYMENT_CONFIRMED_DLQ).build();
    }

}
