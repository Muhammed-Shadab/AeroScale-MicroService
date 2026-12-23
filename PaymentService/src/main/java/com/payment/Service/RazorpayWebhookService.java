package com.payment.Service;

import com.payment.Entity.Transactions;
import com.payment.repository.TransactionsRepository;
import com.razorpay.RazorpayException;
import com.razorpay.Utils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.json.JSONObject;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.RoundingMode;

@Slf4j
@Service
@RequiredArgsConstructor
public class RazorpayWebhookService {

    @Value("${razorpay-webhook-secret}")
    private String webhookSecret;

    private final TransactionsRepository transactionsRepository;
    private final PaymentCompletionService paymentCompletionService;

    @Transactional
    public void handle(String rawBody, String signature) {
        verify(rawBody, signature);

        JSONObject root = new JSONObject(rawBody);
        String event = root.getString("event");

        // payment.failed ko ignore: buyer usi Razorpay order pe dobara try kar sakta hai
        if (!event.equals("payment.captured") && !event.equals("order.paid")) {
            log.info("Webhook event {} ignored", event);
            return;
        }

        JSONObject payment = root.getJSONObject("payload")
                .getJSONObject("payment")
                .getJSONObject("entity");

        String rzpOrderId = payment.optString("order_id");
        Transactions tx = transactionsRepository.findByRazorpayOrderId(rzpOrderId).orElse(null);

        if (tx == null) {
            // Hamara order nahi hai; 2xx do warna Razorpay retry karta rahega
            log.warn("Webhook for unknown razorpay order {}", rzpOrderId);
            return;
        }

        long expectedPaise = tx.getAmount()
                .setScale(2, RoundingMode.HALF_UP)
                .movePointRight(2)
                .longValueExact();

        if (payment.getLong("amount") != expectedPaise || !"INR".equals(payment.getString("currency"))) {
            log.error("Amount/currency mismatch for order {}, COMPLETED mark nahi kiya", tx.getOrderId());
            return;
        }

        paymentCompletionService.complete(tx, payment.getString("id"), null);
    }

    private void verify(String rawBody, String signature) {
        try {
            if (Utils.verifyWebhookSignature(rawBody, signature, webhookSecret)) {
                return;
            }
        } catch (RazorpayException e) {
            log.warn("Webhook signature check failed: {}", e.getMessage());
        }
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid webhook signature");
    }
}
