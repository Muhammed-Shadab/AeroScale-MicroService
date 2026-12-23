package com.inventory.config;

import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.listener.ConditionalRejectingErrorHandler;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

// Queue ki definition dono services mein SAME honi chahiye, warna PRECONDITION_FAILED aayega
@Configuration
public class RabbitConfig {

    public static final String ORDER_INTENT = "order-intent";
    public static final String ORDER_INTENT_DLQ = "order-intent.dlq";
    public static final String CANCEL_ORDER = "order-cancel";
    public static final String CANCEL_ORDER_DLQ = "order-cancel.dlq";
    public static final String ORDER_ACKNOWLEDGED = "order-acknowledged";
    public static final String ORDER_ACKNOWLEDGED_DLQ = "order-acknowledged.dlq";
    public static final String PAYMENT_CONFIRMED = "payment-confirmed";
    public static final String PAYMENT_CONFIRMED_DLQ = "payment-confirmed.dlq";
    public static final String REFUND_INTENT = "refund-intent";
    public static final String REFUND_INTENT_DLQ = "refund-intent.dlq";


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
    public Queue orderCancelQueue() {
        return QueueBuilder.durable(CANCEL_ORDER)
                .deadLetterExchange("")
                .deadLetterRoutingKey(CANCEL_ORDER_DLQ)
                .build();
    }

    @Bean
    public Queue ordercancelDlq() {
        return QueueBuilder.durable(CANCEL_ORDER_DLQ).build();
    }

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

    @Bean
    public Queue refundIntentQueue() {
        return QueueBuilder.durable(REFUND_INTENT)
                .deadLetterExchange("")
                .deadLetterRoutingKey(REFUND_INTENT_DLQ)
                .build();
    }

    @Bean
    public Queue refundIntentDlq() {
        return QueueBuilder.durable(REFUND_INTENT_DLQ).build();
    }


//    @Bean
//    public ConditionalRejectingErrorHandler errorHandler() {
//        return new ConditionalRejectingErrorHandler(new ConditionalRejectingErrorHandler.DefaultExceptionStrategy() {
//            @Override
//            public boolean isFatal(Throwable t) {
//                if (causedByReject(t)) {
//                    return true; // treat as fatal => rejected without logging full stack trace
//                }
//                return super.isFatal(t);
//            }
//
//            private boolean causedByReject(Throwable t) {
//                for (Throwable c = t; c != null; c = c.getCause()) {
//                    if (c instanceof AmqpRejectAndDontRequeueException) {
//                        return true;
//                    }
//                }
//                return false;
//            }
//        });
//    }

}
