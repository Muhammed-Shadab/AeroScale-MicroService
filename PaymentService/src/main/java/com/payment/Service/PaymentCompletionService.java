package com.payment.Service;

import com.payment.Entity.OutboxEvent;
import com.payment.Entity.Transactions;
import com.payment.config.RabbitConfig;
import com.payment.repository.OutboxRepository;
import com.payment.repository.TransactionsRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

// Payment COMPLETED karne ka EK hi raasta: frontend aur webhook dono yahin aate hain
@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentCompletionService {

    private final TransactionsRepository transactionsRepository;
    private final OutboxRepository outboxRepository;
    private final JsonMapper jsonMapper;

    @Transactional
    public void complete(Transactions tx, String paymentId, String signature) {
        int updated = transactionsRepository.markCompleted(
                tx.getId(), paymentId, signature, Transactions.Status.COMPLETED);

        if (updated == 0) {
            log.info("Order {} already COMPLETED, duplicate ignore", tx.getOrderId());
            return;
        }

        outboxRepository.save(OutboxEvent.builder()
                .orderId(tx.getOrderId())
                .payload(jsonMapper.writeValueAsString(tx.getOrderId()))
                .queueName(RabbitConfig.PAYMENT_CONFIRMED)
                .build());
    }
}
