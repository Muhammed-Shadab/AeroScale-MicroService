package com.inventory.service.impl;


import com.inventory.DTO.ProductBatchInfo;

import com.inventory.DTO.Request.ReserveStock;
import com.inventory.DTO.PaymentInfo;
import com.inventory.DTO.UpdateSellerMetricsRequest;
import com.inventory.client.ProductServiceClient;
import com.inventory.client.SellerServiceClient;
import com.inventory.config.RabbitConfig;
import com.inventory.entity.Inventory;
import com.inventory.entity.InventoryReservation;
import com.inventory.entity.OutboxEvent;
import com.inventory.exception.OrderGotCancelled;
import com.inventory.exception.ProductIsNotAvailable;
import com.inventory.repository.InventoryRepository;
import com.inventory.repository.InventoryReservationRepository;
import com.inventory.repository.OutboxRepository;
import com.inventory.service.InventoryService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class InventoryServiceImpl implements InventoryService {

    private final InventoryRepository inventoryRepository;
    private final InventoryReservationRepository reservationRepository;
    private final StockReservationService stockReservationService;
    private final OutboxRepository outboxRepository;
    private final JsonMapper jsonMapper;

    // Hardcoded for now...later tp application.properties
    private static final int LOCK_TIMEOUT_MINUTES = 7;

    @Override
    @Transactional
    public void reserveStock(ReserveStock stocks) {
        if (stocks == null) {
            throw new IllegalArgumentException("Reservation request or product list cannot be empty");
        }

        UUID orderId = UUID.fromString(stocks.getOrderId());

        if (stocks.getStock() <= 0) {
            throw new IllegalArgumentException("Quantity must be greater than zero for product: " + stocks.getProductId());
        }
        // 1.checking if already done or not..idempotency
        Optional<InventoryReservation> existing = reservationRepository
                .findByOrderIdAndProductId(orderId, stocks.getProductId());

        if (existing.isPresent()) {
            if (existing.get().getStatus() == InventoryReservation.ReservationStatus.PENDING) {
                log.info("Stock already reserved for order: {} and product: {}", orderId, stocks.getProductId());
                return; // Already locked for this order, skip locking again
            } else {
                throw new AmqpRejectAndDontRequeueException("Reservation already exists with status: " + existing.get().getStatus());
            }
        }

        // Atomic compare-and-update. No Inventory entity is loaded or mutated.
        int locked = inventoryRepository.lockStock(stocks.getProductId(), stocks.getStock());
        if (locked != 1) {
            // Throwing rolls back the reservation INSERT too.
            throw new AmqpRejectAndDontRequeueException(
                    "Inventory row missing or insufficient available stock. product=" + stocks.getProductId()
                            + ", requested=" + stocks.getStock()
            );
        }

        // 5. Create reservation record
        InventoryReservation reservation = InventoryReservation.builder()
                .productId(stocks.getProductId())
                .orderId(orderId)
                .quantityLocked(stocks.getStock())
                .status(InventoryReservation.ReservationStatus.PENDING)
                .expiresAt(Instant.now().plus(LOCK_TIMEOUT_MINUTES, ChronoUnit.MINUTES))
                .build();

        reservationRepository.save(reservation);

        PaymentInfo paymentInfo = PaymentInfo.builder()
                .orderId(orderId)
                .buyerId(stocks.getBuyerId())
                .amount(stocks.getAmount())
                .build();


        OutboxEvent event = OutboxEvent.builder()
                .orderId(reservation.getOrderId())
                .payload(jsonMapper.writeValueAsString(paymentInfo))
                .queueName(RabbitConfig.ORDER_ACKNOWLEDGED)
                .build();

        outboxRepository.save(event);
    }

    @Override
    @Transactional
    public void confirmStock(UUID orderId) {
        if (orderId == null) {
            throw new IllegalArgumentException("OrderId cannot be null");
        }

        // 1. Order ke saare PENDING reservations fetch
        Optional<InventoryReservation> existing = reservationRepository
                .findByOrderIdAndStatus(orderId, InventoryReservation.ReservationStatus.PENDING);

        if (existing.isEmpty()) {
            log.warn("Reservation is Cancelled  for order: {}", orderId);
            throw new OrderGotCancelled("Order Is Cancelled Your Money will be refunded in 24 Hours");
        }


        InventoryReservation reservation = existing.get();

        if(inventoryRepository.confirmStock(reservation.getId()) == 0) {
            throw new OrderGotCancelled("Order Is Cancelled Your Money will be refunded in 24 Hours");
        }
        inventoryRepository.reduceStock(reservation.getProductId(), reservation.getQuantityLocked());

        // 2. Saare distinct productIds
//        List<UUID> productIds = reservations.stream()
//                .map(InventoryReservation::getProductId)
//                .distinct()
//                .toList();
//
//        // 3. Inventory records ko SINGLE query me batch fetch
//        List<Inventory> inventoryList = inventoryRepository.findByProductIdIn(productIds);
//        Map<UUID, Inventory> inventoryMap = inventoryList.stream()
//                .collect(Collectors.toMap(Inventory::getProductId, Function.identity()));

        // 4. [HTTP CALL 1]: ProductService ko 1 batch call karke saari details
//        Map<UUID, ProductBatchInfo> productInfoMap = productServiceClient.getBatchProductInfo(productIds);

        // 5. In-Memory Map: Seller ID -> Aggregated {revenue, fulfilledCount}
        // Agar order me ek hi seller ke 2 products hain toh unka total yahin jud jayega!
//        Map<UUID, UpdateSellerMetricsRequest> sellerUpdateMap = new HashMap<>();


//            UUID productId = reservation.getProductId();
//            int quantity = reservation.getQuantityLocked();

            // Deduct stock from Inventory


        //Seller metrics calculate karo
//            ProductBatchInfo productInfo = productInfoMap.get(productId);
//            if (productInfo != null && productInfo.getSellerId() != null) {
//                UUID sellerId = productInfo.getSellerId();
//                BigDecimal itemTotal = productInfo.getSalePrice().multiply(BigDecimal.valueOf(quantity));
//
//                // Seller map me aggregate (accumulate) karo
//                sellerUpdateMap.compute(sellerId, (key, existing) -> {
//                    if (existing == null) {
//                        return UpdateSellerMetricsRequest.builder()
//                                .sellerId(sellerId)
//                                .revenue(itemTotal)
//                                .fulfilledCount((long) quantity)
//                                .build();
//                    } else {
//                        existing.setRevenue(existing.getRevenue().add(itemTotal));
//                        existing.setFulfilledCount(existing.getFulfilledCount() + quantity);
//                        return existing;
//                    }
//                });
//            }



        // 6. [HTTP CALL 2]: Seller ko 1 batch call karke sab update
//        if (!sellerUpdateMap.isEmpty()) {
//            List<UpdateSellerMetricsRequest> sellerUpdates = new ArrayList<>(sellerUpdateMap.values());
//            sellerServiceClient.batchUpdateSellerMetrics(sellerUpdates);
//        }

        log.info("Batch stock confirmation & seller update completed successfully for order: {}", orderId);
    }

    @Override
    @Transactional
    public void releaseStock(UUID orderId) {
        if (orderId == null) {
            throw new IllegalArgumentException("OrderId cannot be null");
        }

        // 1. khali pending
        Optional<InventoryReservation> existing = reservationRepository
                .findByOrderIdAndStatus(orderId, InventoryReservation.ReservationStatus.PENDING);

        if (existing.isEmpty()) {
            Optional<InventoryReservation> e = reservationRepository.findByOrderId(orderId);
            if(e.isEmpty())
                log.warn("No reservations found for cancelled order: {}", orderId);
            return; // Idempotent: already cancelled or already expired
        }

        InventoryReservation reservation = existing.get();

        // CAS stops duplicate cancellation and cancel-vs-confirm races.
        int transitioned = reservationRepository.markCancelledIfPending(reservation.getId());
        if (transitioned == 1) {
            int decremented = inventoryRepository.releaseLockedStock(
                    reservation.getProductId(),
                    reservation.getQuantityLocked()
            );

            if (decremented != 1) {

                // Throwing rolls back the status transition and every prior release
                // in this order transaction. No Math.max(0, ...) masking.
                throw new IllegalStateException(
                        "Cannot release locked stock: counter is lower than reservation quantity. "
                                + "order=" + orderId
                                + ", product=" + reservation.getProductId()
                                + ", quantity=" + reservation.getQuantityLocked()
                );
            }
            else System.out.println("properly Cancelled bro!!!!!!");
        }else throw new IllegalStateException("Cannot Release the stock bcz its not in pending state");


        log.info("Successfully released stock for order: {}", orderId);
    }

    @Override
    @Transactional
    public void releaseExpiredReservations() {
        // Find everything that is PENDING but the timer has run out
        List<InventoryReservation> expiredLocks = reservationRepository
                .findByStatusAndExpiresAtBefore(InventoryReservation.ReservationStatus.PENDING, Instant.now());

        if (expiredLocks.isEmpty()) {
            return;
        }

        log.info("Found {} expired stock reservations. Releasing locks...", expiredLocks.size());

        for (InventoryReservation reservation : expiredLocks) {
            Inventory inventory = inventoryRepository.findByProductId(reservation.getProductId())
                    .orElseThrow(() -> new IllegalStateException("Inventory record not found"));

            //calling redis to force cancel
            stockReservationService.releaseForOrder(reservation.getOrderId());

            // Release the lock back to the available pool
            reservationRepository.expireReservationAndReleaseStock(reservation.getId());
        }
    }

    @Override
    @Transactional
    public void initializeInventory(UUID productId, int quantity) {
        // Prevent duplicate ledger creation
        if (inventoryRepository.findByProductId(productId).isPresent()) {
            throw new IllegalStateException("Inventory ledger already exists for this product");
        }

        Inventory newLedger = Inventory.builder()
                .productId(productId)
                .totalStock(quantity)
                .totalStockAdded(quantity)
                .lockedStock(0)
                .build();

        inventoryRepository.save(newLedger);
    }

    @Override
    @Transactional
    public void addStock(UUID productId, int additionalQuantity) {
        if (additionalQuantity <= 0) {
            throw new IllegalArgumentException("Restock quantity must be strictly greater than zero");
        }

        Inventory inventory = inventoryRepository.findByProductId(productId)
                .orElseThrow(() -> new IllegalStateException("Inventory ledger not found for this product"));

        // Add the new shipment to the physical total
        inventory.setTotalStock(inventory.getTotalStock() + additionalQuantity);
        inventory.setTotalStockAdded(inventory.getTotalStockAdded() + additionalQuantity);

        log.info("Restocked {} units for product {}. New Total: {}",
                additionalQuantity, productId, inventory.getTotalStock());
    }


    // Helper method
    private InventoryReservation getPendingReservationOrThrow(UUID orderId, UUID productId) {
        InventoryReservation reservation = reservationRepository.findByOrderIdAndProductId(orderId, productId)
                .orElseThrow(() -> new IllegalStateException("No active reservation found for this order"));

        if (reservation.getStatus() != InventoryReservation.ReservationStatus.PENDING) {
            throw new IllegalStateException("Reservation is not in PENDING state");
        }
        return reservation;
    }

    @Override
    public int getStock(UUID productId) {
        if(productId == null) throw new RuntimeException("Product id should Not be Null!!");

        Inventory inventory = inventoryRepository.findByProductId(productId).
                orElseThrow(() -> new ProductIsNotAvailable("Product Not Available!!"));
        return inventory.getAvailableStock();
    }

    @Override
    public Map<UUID, List<Integer>> getTotalStockThatAdded(List<UUID> productIdList) {

        Map<UUID, List<Integer>> res = new HashMap<>();

        for(UUID id: productIdList) {
            Inventory inventory = inventoryRepository.findByProductId(id).
                    orElseThrow(() -> new ProductIsNotAvailable("Product Not Available!!"));

            List<Integer> row = new ArrayList<>();
            row.add(inventory.getTotalStockAdded());
            row.add(inventory.getAvailableStock());

            res.put(id, row);
        }

        return res;
    }

    public boolean doesReservationExists(UUID orderId) {
        return reservationRepository.existsByOrderId(orderId);
    }
}