package com.Order.Kafka;

import com.Order.entity.ProcessedEvent;
import com.Order.repository.ProcessedEventRepository;
import com.Order.service.OrderService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.util.Map;
import java.util.function.Consumer;

@Service
public class KafkaConsumer {

    private static final Logger log = LoggerFactory.getLogger(KafkaConsumer.class);

    private final ProcessedEventRepository processed;
    private final Map<String, Consumer<String>> handlers;
    private final OrderService orderService;

    public KafkaConsumer(ProcessedEventRepository processed, JsonMapper jsonMapper , OrderService orderService) {
        this.processed = processed;
        // event_type -> class + handler
        this.handlers = Map.of(
                EventTypes.ORDER_COMPLETED,
                json -> orderService.confirmOrder(jsonMapper.readValue(json, OrderCompletedEvent.class)));
        this.orderService = orderService;
    }

    @Transactional
    @KafkaListener(topics = KafkaTopicConfig.TOPIC)
    public void listen(String payload,
                       @Header("event_id") byte[] idHeader,
                       @Header("event_type") byte[] typeHeader) {
        String eventId = new String(idHeader, java.nio.charset.StandardCharsets.UTF_8);
        String type = new String(typeHeader, java.nio.charset.StandardCharsets.UTF_8);

        if (processed.existsById(eventId)) {
            return;
        }
        Consumer<String> handler = handlers.get(type);
        if (handler == null) {
            log.warn("Ignoring unknown event type {}", type);
            return;
        }
        handler.accept(payload);
        processed.save(new ProcessedEvent(eventId));
    }

    private void onCreated(OrderCompletedEvent event) {
        log.info("Order created: {}", event);
    }

}
