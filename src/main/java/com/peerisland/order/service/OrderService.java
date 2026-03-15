package com.peerisland.order.service;

import com.peerisland.order.dto.CreateOrderRequest;
import com.peerisland.order.model.Order;
import com.peerisland.order.model.OrderStatus;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;

@Service
public class OrderService {

    private final ConcurrentHashMap<String, Order> orderStore = new ConcurrentHashMap<>();
    private final AtomicLong orderSequence = new AtomicLong(1);

    /**
     * Creates a new order with the given items. All new orders start with PENDING status.
     */
    public Order createOrder(CreateOrderRequest request) {
        String orderId = "ORD-" + orderSequence.getAndIncrement() + "-" + UUID.randomUUID().toString().substring(0, 8);
        Order order = Order.builder()
                .id(orderId)
                .customerId(request.getCustomerId())
                .status(OrderStatus.PENDING)
                .items(new java.util.ArrayList<>(request.getItems()))
                .createdAt(java.time.Instant.now())
                .updatedAt(java.time.Instant.now())
                .build();
        orderStore.put(orderId, order);
        return order;
    }

    /**
     * Retrieves order details by order ID.
     */
    public Optional<Order> getOrderById(String orderId) {
        return Optional.ofNullable(orderStore.get(orderId));
    }

    /**
     * Updates the status of an order.
     */
    public Optional<Order> updateOrderStatus(String orderId, OrderStatus newStatus) {
        return Optional.ofNullable(orderStore.computeIfPresent(orderId, (id, order) -> {
            Order updated = Order.builder()
                    .id(order.getId())
                    .customerId(order.getCustomerId())
                    .status(newStatus)
                    .items(order.getItems())
                    .createdAt(order.getCreatedAt())
                    .updatedAt(java.time.Instant.now())
                    .build();
            return updated;
        }));
    }

    /**
     * Lists all orders, optionally filtered by status.
     */
    public List<Order> listAllOrders(OrderStatus statusFilter) {
        return orderStore.values().stream()
                .filter(order -> statusFilter == null || order.getStatus() == statusFilter)
                .sorted((a, b) -> b.getCreatedAt().compareTo(a.getCreatedAt()))
                .collect(Collectors.toList());
    }

    /**
     * Cancels an order. Only allowed when status is PENDING.
     *
     * @return Optional containing the cancelled order, or empty if order not found or not cancellable
     */
    public Optional<Order> cancelOrder(String orderId) {
        Order order = orderStore.get(orderId);
        if (order == null) {
            return Optional.empty();
        }
        if (order.getStatus() != OrderStatus.PENDING) {
            throw new IllegalStateException("Order can only be cancelled when status is PENDING. Current status: " + order.getStatus());
        }
        return updateOrderStatus(orderId, OrderStatus.CANCELLED);
    }

    /**
     * Background job: Updates all PENDING orders to PROCESSING.
     * Called by the scheduler every 5 minutes.
     */
    public int promotePendingToProcessing() {
        int count = 0;
        for (Order order : orderStore.values()) {
            if (order.getStatus() == OrderStatus.PENDING) {
                updateOrderStatus(order.getId(), OrderStatus.PROCESSING);
                count++;
            }
        }
        return count;
    }
}
