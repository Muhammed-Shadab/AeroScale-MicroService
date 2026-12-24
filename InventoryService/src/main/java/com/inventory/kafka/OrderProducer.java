//package com.inventory.kafka;
//
//import org.slf4j.Logger;
//import org.slf4j.LoggerFactory;
//import org.springframework.kafka.core.KafkaTemplate;
//import org.springframework.stereotype.Service;
//
//@Service
//
//public class OrderProducer {
//
//    private static final Logger log = LoggerFactory.getLogger(OrderProducer.class);
//
//    private final KafkaTemplate<String, OrderCompletedEvent> kafkaTemplate;
//
//    public OrderProducer(KafkaTemplate<String, OrderCompletedEvent> kafkaTemplate) {
//        this.kafkaTemplate = kafkaTemplate;
//    }
//
//    public void publish(OrderCompletedEvent event) {
//        kafkaTemplate.send(KafkaTopicConfig.TOPIC, event.orderId(), event)
//                .whenComplete((result, ex) -> {
//                    if (ex != null) {
//                        log.error("Failed to publish {}", event, ex);
//                    } else {
//                        log.info("Published {} to partition {} at offset {}", event,
//                                result.getRecordMetadata().partition(),
//                                result.getRecordMetadata().offset());
//                    }
//                });
//    }
//}
