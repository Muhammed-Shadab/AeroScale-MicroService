package com.inventory.repository;

import com.inventory.entity.OutboxEvent;
import com.inventory.entity.OutboxKafkaEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface OutboxKafkaRepository extends JpaRepository<OutboxKafkaEvent, Integer> {
    @Query(value = """
            SELECT * FROM outbox_kafka_event
            WHERE status = 'PENDING'
            ORDER BY created_at
            LIMIT 50
            FOR UPDATE SKIP LOCKED
            """, nativeQuery = true)
    List<OutboxKafkaEvent> lockPendingBatchKafka();
}
