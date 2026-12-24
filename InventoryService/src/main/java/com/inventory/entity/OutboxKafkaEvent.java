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
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id; // gives the publishing order

    private String eventId;
    private String aggregateId;
    private String eventType;

    @Column(length = 4000)
    private String payload;

    private Instant createdAt;
    private Instant sentAt; // null = not sent yet



    public OutboxKafkaEvent(String aggregateId, String eventType, String payload) {
        this.eventId = UUID.randomUUID().toString();
        this.aggregateId = aggregateId;
        this.eventType = eventType;
        this.payload = payload;
        this.createdAt = Instant.now();
    }

    public void markSent() {
        this.sentAt = Instant.now();
    }



}
