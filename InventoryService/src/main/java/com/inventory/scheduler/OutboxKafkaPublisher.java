package com.inventory.scheduler;

import com.inventory.entity.OutboxKafkaEvent;
import com.inventory.kafka.KafkaTopicConfig;
import com.inventory.repository.OutboxKafkaRepository;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

// Assumes a single running instance of the app
@Component
public class OutboxKafkaPublisher {

    private static final Logger log = LoggerFactory.getLogger(OutboxKafkaPublisher.class);

    private final OutboxKafkaRepository outbox;
    private final KafkaTemplate<String, String> kafka;

    public OutboxKafkaPublisher(OutboxKafkaRepository outbox, KafkaTemplate<String, String> kafka) {
        this.outbox = outbox;
        this.kafka = kafka;
    }

    @Scheduled(fixedDelay = 1000)
    public void publishPending() {
        for (OutboxKafkaEvent e : outbox.findTop100BySentAtIsNullOrderByIdAsc()) {
            var record = new ProducerRecord<>(KafkaTopicConfig.TOPIC, e.getAggregateId(), e.getPayload());
            record.headers().add("event_id", e.getEventId().getBytes(StandardCharsets.UTF_8));
            record.headers().add("event_type", e.getEventType().getBytes(StandardCharsets.UTF_8));
            try {
                kafka.send(record).get(10, TimeUnit.SECONDS); // wait for the ack
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                return;
            } catch (Exception ex) {
                log.error("Publish failed for event {}, will retry", e.getEventId(), ex);
                return; // stop here to keep the order
            }
            e.markSent();
            outbox.save(e);
        }
    }
}
