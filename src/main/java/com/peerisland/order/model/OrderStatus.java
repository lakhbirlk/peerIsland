package com.peerisland.order.model;

/**
 * Represents the lifecycle status of an order.
 */
public enum OrderStatus {
    PENDING,      // Order placed, awaiting processing
    PROCESSING,   // Order is being prepared/fulfilled
    SHIPPED,      // Order has been dispatched
    DELIVERED,    // Order has been delivered to customer
    CANCELLED     // Order was cancelled (only from PENDING)
}
