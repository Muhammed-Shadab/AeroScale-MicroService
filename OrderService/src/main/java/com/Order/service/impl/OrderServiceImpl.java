package com.Order.service.impl;

import com.Order.Client.BuyerClient;
import com.Order.Client.InventoryClient;
import com.Order.Client.PaymentClient;
import com.Order.Client.ProductClient;
import com.Order.Kafka.OrderCompletedEvent;
import com.Order.dto.request.*;
import com.Order.dto.response.*;

import com.Order.entity.*;
import com.Order.exception.*;
import com.Order.messaging.RabbitConfig;
import com.Order.repository.OrderItemRepository;
import com.Order.repository.OrderRepository;
import com.Order.repository.OutboxRepository;
import com.Order.service.OrderService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.*;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClientException;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor

public class OrderServiceImpl implements OrderService {

    @Value("${razorpay-key}")
    private String key;

    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;


    private final ProductClient productClient;
    private final PaymentClient paymentClient;
    private final InventoryClient inventoryClient;
    private final StockReservationService stockReservationService;
    private final JsonMapper jsonMapper;
    private final OutboxRepository outboxRepository;
    private final TransactionalService transactionalService;


//    @Transactional(rollbackFor = Exception.class)
    @Override
    public ResponseEntity<String> createOrder(UUID buyerId, CheckoutRequest request){

        if (request.getIdempotencyKey() == null || request.getIdempotencyKey().isBlank()) {
            throw new OrderValidationException("Idempotency key is required");
        }

        // 2. Fetch Cart
        CartInfo cartItem = request.getCartInfo();

        if (cartItem == null) {
            throw new EmptyCartException("Cannot place an order with an empty cart");
        }

        // Ye teeno null/invalid hote toh aage NPE aata (aur wo bhi Redis seat lene ke BAAD). Pehle hi rok do.
        if (cartItem.getProductId() == null) {
            throw new OrderValidationException("Product id is required to place an order");
        }
        if (cartItem.getItemCount() <= 0) {
            throw new OrderValidationException("Item count must be at least 1");
        }
        if (cartItem.getPricePerItem() == null) {
            throw new OrderValidationException("Price per item is required to place an order");
        }

        OrderAddress snapshotAddress = OrderAddress.builder()
                .recipientName(request.getRecipientName())
                .recipientPhoneNo(request.getRecipientPhoneNo())
                .addressLine1(request.getAddressLine1())
                .addressLine2(request.getAddressLine2())
                .city(request.getCity())
                .state(request.getState())
                .pincode(request.getPincode())
                .country(request.getCountry())
                .build();

        // 4. Initialize Order (Pre-generate UUID so Inventory can use it)
        UUID orderId = UUID.randomUUID();
        Orders order = Orders.builder()
                .id(orderId)
                .buyerId(buyerId)
                .idempotencyKey(request.getIdempotencyKey())
                .shippingAddressSnapshot(snapshotAddress)
                .status(Orders.OrderStatus.PENDING)
                .totalAmount(BigDecimal.ZERO)
                .build();

        BigDecimal calculatedTotal = BigDecimal.ZERO;

        List<ProductIdAndStockToReserv> list = new ArrayList<>();

        list.add(new ProductIdAndStockToReserv(cartItem.getProductId(), cartItem.getItemCount()));


        //here we are supppose to update the redis
        // and get the product info so that we can create the order items with seller id etc

        ReserveResponse res = stockReservationService.reserve(
                buyerId, cartItem.getProductId(), cartItem.getItemCount(), orderId, request.getIdempotencyKey());

        if (res.status() == ReserveStatus.DUPLICATE_REQUEST) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body("Order Already Exist");
        }
        if (res.status() != ReserveStatus.RESERVED) {
            throw new RedisException("Error while Reserving stock in Redis " + res.status(), res.status());
        }

        try{

            List<String> redisResponse = res.info();
            UUID sellerId = UUID.fromString(redisResponse.get(0));

            BigDecimal unitPrice = new BigDecimal(redisResponse.get(1));

        if(cartItem.getPricePerItem().compareTo(unitPrice) != 0) throw  new OrderValidationException("The frontend price doesnt match with the actual price!!!!");


            BigDecimal subTotal = unitPrice.multiply(BigDecimal.valueOf(cartItem.getItemCount()));

            calculatedTotal = calculatedTotal.add(subTotal);

            ReserveStock reserveStock = ReserveStock.builder()
                    .productId(cartItem.getProductId())
                    .orderId(orderId.toString())
                    .stock(cartItem.getItemCount())
                    .buyerId(buyerId)
                    .amount(calculatedTotal)
                    .build();

            OrderItem orderItem = OrderItem.builder()
                    .productId(cartItem.getProductId())
                    .quantity(cartItem.getItemCount())
                    .unitPriceAtPurchase(unitPrice)
                    .sellerId(sellerId)
                    .subTotal(subTotal)
                    .build();

            order.addOrderItem(orderItem);


            order.setTotalAmount(calculatedTotal);

            OutboxEvent event = OutboxEvent.builder()
                    .orderId(order.getId())
                    .payload(jsonMapper.writeValueAsString(reserveStock))
                    .queueName(RabbitConfig.ORDER_INTENT)
                    .build();

            transactionalService.CheckoutTransaction(order , reserveStock , event);
        }
        catch (RuntimeException e){
            try {
                stockReservationService.rollback(orderId);   // stock + quota + idem key wapas
            } catch (RuntimeException ex) {
                log.error("Rollback failed for order {}", orderId, ex);  // expiry worker 90s me sambhal lega
            }
            throw e;
        }



//        paymentClient.createRazorPayOrder(new OrderDetails(savedOrder.getId(), savedOrder.getTotalAmount()));
        return ResponseEntity.status(HttpStatus.CREATED).body(orderId.toString());
    }

    private List<String> validateFromRedis(UUID buyerId, UUID productId, int itemCount,UUID orderId, UUID idempotencyKey) {
        ReserveResponse res = stockReservationService.reserve(
                buyerId, productId, itemCount, orderId, idempotencyKey.toString());

        if (res.status() == ReserveStatus.DUPLICATE_REQUEST) {
//            return ResponseEntity.status(HttpStatus.CONFLICT).body("Order Already Exist");
            return List.of("order already exist");
        }
        if (res.status() != ReserveStatus.RESERVED) {
            throw new RedisException("Error while Reserving stock in Redis " + res.status(), res.status());
        }
        return res.info();
    }

    @Override
    @Transactional
    public void cancelOrder(UUID buyerId, UUID orderId) {
        Orders order = orderRepository.findByIdAndBuyerId(orderId, buyerId)
                .orElseThrow(() -> new OrderNotAvailabe("Order not found or access denied"));

        // We only allow cancellation if payment hasn't been confirmed yet
        if (order.getStatus() != Orders.OrderStatus.PENDING) {
            throw new InvalidOrderStateException("Only PENDING orders can be cancelled");
        }

        for (OrderItem item : order.getOrderItems()) {
            item.setStatus(OrderItem.OrderItemStatus.CANCELLED);
        }

        order.setStatus(Orders.OrderStatus.CANCELLED);

        orderRepository.save(order);

        OrderItem item = order.getOrderItems().get(0);

        ReserveStock reserveStock = ReserveStock.builder()
                .productId(item.getProductId())
                .orderId(orderId.toString())
                .stock(item.getQuantity())
                .buyerId(buyerId)
                .amount(item.getSubTotal())
                .build();

        OutboxEvent event = OutboxEvent.builder()
                .orderId(orderId)
                .payload(jsonMapper.writeValueAsString(reserveStock))
                .queueName(RabbitConfig.CANCEL_ORDER)
                .build();

        outboxRepository.save(event);
    }

    @Override
    @Transactional
    public void confirmOrder(OrderCompletedEvent event) {
        UUID orderId = UUID.fromString(event.orderId());
        Orders order = orderRepository.findById(orderId)
                .orElseThrow(() -> new OrderNotAvailabe("Order not found"));

        if (order.getStatus() != Orders.OrderStatus.PENDING) {
            throw new InvalidOrderStateException("Only PENDING orders can be confirmed");
        }

        // Tell the Vault to permanently deduct the physical stock
        for (OrderItem item : order.getOrderItems()) {
            item.setStatus(OrderItem.OrderItemStatus.CONFIRMED);
        }

        order.setStatus(Orders.OrderStatus.CONFIRMED);


        orderRepository.save(order);
    }

    @Override
    public OrdersResponseOfBuyer getOrderOfBuyer(UUID id, Pageable pageable, Orders.OrderStatus status) {
        if(id == null) throw new IllegalArgumentException("login first");
        List<Orders> orderList = orderRepository.findOrdersOfBuyer(id,pageable,status);

        OrdersResponseOfBuyer response = new OrdersResponseOfBuyer();
        response.setLast(true);
        response.setTotalElements(orderList.size());
        response.setTotalPages(1);
        response.setNumber(1);
        response.setSize(orderList.size());



        if(!orderList.isEmpty()) {

            Set<String> set = new HashSet<>();
            for (Orders order : orderList) {
                for (OrderItem orderItem : order.getOrderItems()) {
                    set.add(orderItem.getProductId().toString());
                }
            }


            Map<UUID, ProductInfo> productInfoMap = productClient.getProductInfo(new ArrayList<>(set));
            if (productInfoMap == null) {
                throw new ExternalServiceException("Product service returned no product details");
            }


            List<String> orderIds = new ArrayList<>();
            for (Orders order : orderList) {
                orderIds.add(order.getId().toString());
            }
            Map<UUID, String> rzpIdMap = paymentClient.getRzrPayOrderId(orderIds);
            if (rzpIdMap == null) {
                throw new ExternalServiceException("Payment service returned no payment details");
            }

            List<OrderResponse> contentList = new ArrayList<>();
            for (Orders order : orderList) {
                List<OrderItemResponse> orderItemResponses = new ArrayList<>();
                for (OrderItem orderItem : order.getOrderItems()) {
                    ProductInfo productInfo = productInfoMap.get(orderItem.getProductId());
                    if (productInfo == null) {
                        throw new ExternalServiceException(
                                "Product details not found for product " + orderItem.getProductId());
                    }
                    orderItemResponses.add(OrderItemResponse.fromEntity(orderItem,
                            productInfo.getProductName(),
                            productInfo.getImageUrl()));
                }
                contentList.add(OrderResponse.fromEntity(order, rzpIdMap.get(order.getId()), key, null, orderItemResponses));
            }

            response.setContent(contentList);
        }

        return response;
    }


    @Override
    public List<SellerOrderResponse> getOrderRelatedToSeller(UUID id, int page, int size, OrderItem.OrderItemStatus status) {
        Pageable pageable = PageRequest.of(page, size, Sort.by("createdAt").descending());
        Page<OrderItem> ordersPage = orderItemRepository.findOrdersOfSeller(id, status, pageable);

        List<OrderItem> ordersList = ordersPage.get().toList();

        List<SellerOrderResponse> sellerOrderResponses = new ArrayList<>();
        for(OrderItem oi: ordersList) {
            UUID productId = oi.getProductId();

            Map<UUID, ProductInfo> productMap = productClient.getProductInfo(List.of(productId.toString()));
            ProductInfo product = (productMap == null) ? null : productMap.get(productId);
            if (product == null) {
                throw new ExternalServiceException("Product details not found for product " + productId);
            }


            ProductDetails productDetails = ProductDetails.builder()
                    .productId(product.getProductId())
                    .imageUrl(product.getImageUrl())
                    .productName(product.getProductName())
                    .quantity(oi.getQuantity())
                    .unitPrice(oi.getUnitPriceAtPurchase())
                    .subTotal(oi.getSubTotal())
                    .build();


            sellerOrderResponses.add(SellerOrderResponse.builder()
                    .orderId(oi.getId().toString())
                    .status(oi.getStatus().toString())
                    .item(productDetails)
                    .shippingAddress(oi.getOrder().getShippingAddressSnapshot())
                    .sellerTotal(oi.getSubTotal())
                    .build());
        }

        return sellerOrderResponses;
    }

    @Override
    @Transactional
    public ResponseEntity<?> updateOrderStatus(UUID id, UUID orderId) {


        OrderItem orderItem = orderItemRepository.findById(orderId)
                .orElseThrow(() -> new OrderNotAvailabe("orderItem Record Not found!!"));

        if(!Boolean.TRUE.equals(productClient.IsProductExist(orderItem.getProductId()))) {
            throw new ProductIsNotAvailable("Only Owner can perform this transition!!");
        }

        if(orderItem.getStatus().toString().equals("PENDING")) throw new OrderValidationException("Order Is in Pending State!!");
        else if(orderItem.getStatus().toString().equals("CONFIRMED")) orderItem.setStatus(OrderItem.OrderItemStatus.SHIPPED);
        else if(orderItem.getStatus().toString().equals("SHIPPED")) orderItem.setStatus(OrderItem.OrderItemStatus.DELIVERED);
        else throw new InvalidOrderStateException("Order is in " + orderItem.getStatus() + "status and bcz of this the transition is not possible");


        return new ResponseEntity<>(HttpStatus.CREATED);
    }
    @Override
    public List<OrderItem> getOrdersOfThisDuration(Instant start, Instant end, UUID id) {
        return orderItemRepository.getOrOrderItemsBetweenThisDuration(id, start, end);
    }

    @Override
    public OrderInfo getOrderInfo(UUID orderId) {
        Optional<Orders> existing = orderRepository.findById(orderId);
        if(existing.isEmpty()) return null;

        Orders order = existing.get();

        OrderInfo res = OrderInfo.builder()
                .sellerId(order.getOrderItems().get(0).getSellerId())
                .price(order.getTotalAmount())
                .count(order.getOrderItems().get(0).getQuantity())
                .build();

        return res;
    }
}
