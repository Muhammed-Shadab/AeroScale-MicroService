package com.payment.Service;

import com.payment.DTO.Request.CreatePaymentOrderRequest;
import com.razorpay.RazorpayException;

public interface RabbitMqListener {

    void createRazorPayOrder(CreatePaymentOrderRequest paymentInfo) throws RazorpayException;
}