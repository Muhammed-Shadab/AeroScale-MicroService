package com.inventory.entity;


import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Getter
@Setter
@Entity
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Table(name = "outbox_kafka_event", indexes = @Index(name = "idx_outbox_status_created", columnList = "status, createdAt"))
public class OutboxKafkaEvent {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, updatable = false)
    private String Key;

    @Column(nullable = false, updatable = false)
    private String TopicName;

    @Column(nullable = false, updatable = false, columnDefinition = "text")
    private String payload;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    @Builder.Default
    private OutboxEvent.Status status = OutboxEvent.Status.PENDING;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    private Instant sentAt;

    public enum Status { PENDING, SENT }

    @PrePersist
    void init() {
        createdAt = Instant.now();
    }


}
