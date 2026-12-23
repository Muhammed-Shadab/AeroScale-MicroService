package com.inventory.rabbitScheduler;

import com.inventory.entity.OutboxEvent;
import com.inventory.entity.OutboxKafkaEvent;
import com.inventory.repository.OutboxKafkaRepository;
import com.inventory.repository.OutboxRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.concurrent.TimeUnit;

@Slf4j
@Component
@RequiredArgsConstructor
public class OutboxPublisher {

    private final OutboxRepository outboxRepository;
    private final RabbitTemplate rabbitTemplate;

    private final OutboxKafkaRepository outboxKafkaRepository;

    @Scheduled(fixedDelayString = "${outbox.poll-ms:5000}")
    @Transactional
    public void publishPending() {
        for (OutboxEvent event : outboxRepository.lockPendingBatch()) {
            try {
                Message message = MessageBuilder
                        .withBody(event.getPayload().getBytes(StandardCharsets.UTF_8))
                        .setContentType(MessageProperties.CONTENT_TYPE_JSON)
                        .setDeliveryMode(MessageDeliveryMode.PERSISTENT)
                        .setMessageId(event.getId().toString())
                        .build();

                CorrelationData correlation = new CorrelationData(event.getId().toString());
                rabbitTemplate.send("", event.getQueueName(), message, correlation);

                // Broker ka ACK aane par hi SENT mark karo
                CorrelationData.Confirm confirm = correlation.getFuture().get(10, TimeUnit.SECONDS);
                if (!confirm.ack() || correlation.getReturned() != null) {
                    log.warn("Broker ne message accept nahi kiya, order {} baad mein retry hoga", event.getOrderId());
                    break;
                }

                event.setStatus(OutboxEvent.Status.SENT);
                event.setSentAt(Instant.now());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            } catch (Exception e) {
                log.error("Publish fail, order {} PENDING hi rahega", event.getOrderId(), e);
                break;
            }
        }
    }

    @Scheduled(fixedDelayString = "${outbox.poll-ms:5000}")
    @Transactional
    public void publishPendingKafka() {
        for (OutboxKafkaEvent event : outboxKafkaRepository.lockPendingBatchKafka()) {

        }
    }


}
