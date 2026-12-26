package com.Order.service.impl;

import com.Order.dto.request.ReserveStock;
import com.Order.entity.Orders;
import com.Order.entity.OutboxEvent;
import com.Order.repository.OrderRepository;
import com.Order.repository.OutboxRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class TransactionalService {
    private final OrderRepository orderRepository;
    private final OutboxRepository outboxRepository;

    @Transactional
    public UUID CheckoutTransaction (Orders order , ReserveStock reserveStock , OutboxEvent outboxEvent) throws RuntimeException{

            if(orderRepository.save(order) != null){
                outboxRepository.save(outboxEvent);
            }



        return order.getId();


    }

}
