package com.inventory.controller;

import com.inventory.DTO.Request.ReserveStock;
import com.inventory.service.InventoryService;
import com.inventory.service.RabbitMqListener;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/inv")
@RequiredArgsConstructor
public class InventoryController {

    private final InventoryService inventoryService;
    private final RabbitMqListener rabbitService;

    @GetMapping("/getProductStock/{productId}")
    public int getStockOfProduct(@PathVariable UUID productId) {
        return inventoryService.getStock(productId);
    }

    @PutMapping("/initializeInventory/{productId}/{Quantity}")
    public ResponseEntity<?> initializeInventory(@PathVariable UUID productId, @PathVariable int Quantity) {
        inventoryService.initializeInventory(productId, Quantity);
        return ResponseEntity.status(HttpStatus.CREATED).body("Inventory Updated Sucesfully Successfully");
    }

    @PostMapping("/getStockMetaData")
    public ResponseEntity<Map<UUID, List<Integer>>> getTotalStockThatAdded(@RequestBody List<UUID> productIdList) {
        return ResponseEntity.status(HttpStatus.CREATED).body(inventoryService.getTotalStockThatAdded(productIdList));
    }

    @PutMapping("/addStock/{productId}/{quantity}")
    public ResponseEntity<?> addStock(@PathVariable UUID productId
                                    , @PathVariable int quantity
                                    , @AuthenticationPrincipal(expression = "id") UUID sellerId) {
        inventoryService.addStock(productId, quantity);
        return ResponseEntity.status(HttpStatus.CREATED).body("stock successfully updated");
    }

//    @PostMapping("/updateStock")
//    public ResponseEntity<?> updateStock(@RequestBody ReserveStock stocks) {
//        rabbitService.markOrderInRedis(stocks);
//        return ResponseEntity.status(HttpStatus.CREATED).body("Stocks Updated Succesfully");
//    }

//    @PutMapping("/releaseStock/{orderId}")
//    public ResponseEntity<?> releaseStock(@PathVariable UUID orderId) {
//
//        rabbitService.cancelOrder(orderId);
//        return ResponseEntity.ok("Stock successfully released for order: " + orderId);
//    }


    @PutMapping("/confirmStock/{orderId}")
    public ResponseEntity<?> confirmStock(@PathVariable UUID orderId) {
        inventoryService.confirmStock(orderId);
        return ResponseEntity.ok("Stock confirmed for order: " + orderId);
    }



}
