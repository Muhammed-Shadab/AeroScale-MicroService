package com.payment.Service.impl;

import com.payment.DTO.Request.CreatePaymentOrderRequest;
import com.payment.DTO.Response.RazorPayOrderResponse;
import com.payment.Service.PaymentService;
import com.payment.Service.RabbitMqListener;
import com.payment.config.RabbitConfig;

import com.razorpay.RazorpayException;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class RabbitMqListenerImpl implements RabbitMqListener {

    private final PaymentService paymentService;

    @Override
    @RabbitListener(queues = RabbitConfig.ORDER_ACKNOWLEDGED)
    public void createRazorPayOrder( CreatePaymentOrderRequest paymentInfo) throws RazorpayException {

        log.info("Received order acknowledged event: {}", paymentInfo.getOrderId());

        RazorPayOrderResponse response = paymentService.createRazorPayOrder(paymentInfo);

        log.info("Razorpay order created/reused: {}", response.getOrderId());
    }
}