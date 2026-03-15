package com.peerisland.order.service;

import com.peerisland.order.dto.CreateOrderRequest;
import com.peerisland.order.model.Order;
import com.peerisland.order.model.OrderItem;
import com.peerisland.order.model.OrderStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OrderServiceTest {

    private OrderService orderService;

    @BeforeEach
    void setUp() {
        orderService = new OrderService();
    }

    private CreateOrderRequest createSampleRequest() {
        return CreateOrderRequest.builder()
                .customerId("CUST-001")
                .items(List.of(
                        OrderItem.builder()
                                .productId("P1")
                                .productName("Widget")
                                .quantity(2)
                                .unitPrice(new BigDecimal("19.99"))
                                .build(),
                        OrderItem.builder()
                                .productId("P2")
                                .productName("Gadget")
                                .quantity(1)
                                .unitPrice(new BigDecimal("49.99"))
                                .build()
                ))
                .build();
    }

    @Test
    @DisplayName("Should create order with PENDING status")
    void createOrder_setsPendingStatus() {
        Order order = orderService.createOrder(createSampleRequest());

        assertThat(order.getId()).startsWith("ORD-");
        assertThat(order.getStatus()).isEqualTo(OrderStatus.PENDING);
        assertThat(order.getCustomerId()).isEqualTo("CUST-001");
        assertThat(order.getItems()).hasSize(2);
        assertThat(order.getTotalAmount()).isEqualByComparingTo(new BigDecimal("89.97"));
    }

    @Test
    @DisplayName("Should retrieve order by ID")
    void getOrderById_returnsOrder() {
        Order created = orderService.createOrder(createSampleRequest());
        Optional<Order> found = orderService.getOrderById(created.getId());

        assertThat(found).isPresent();
        assertThat(found.get().getId()).isEqualTo(created.getId());
    }

    @Test
    @DisplayName("Should return empty for non-existent order")
    void getOrderById_returnsEmptyForMissing() {
        assertThat(orderService.getOrderById("NON-EXISTENT")).isEmpty();
    }

    @Test
    @DisplayName("Should update order status")
    void updateOrderStatus_works() {
        Order created = orderService.createOrder(createSampleRequest());
        orderService.updateOrderStatus(created.getId(), OrderStatus.SHIPPED);

        Order updated = orderService.getOrderById(created.getId()).orElseThrow();
        assertThat(updated.getStatus()).isEqualTo(OrderStatus.SHIPPED);
    }

    @Test
    @DisplayName("Should list all orders")
    void listAllOrders_returnsAll() {
        orderService.createOrder(createSampleRequest());
        orderService.createOrder(createSampleRequest());

        List<Order> orders = orderService.listAllOrders(null);
        assertThat(orders).hasSize(2);
    }

    @Test
    @DisplayName("Should filter orders by status")
    void listAllOrders_filtersByStatus() {
        Order o1 = orderService.createOrder(createSampleRequest());
        orderService.updateOrderStatus(o1.getId(), OrderStatus.PROCESSING);
        orderService.createOrder(createSampleRequest()); // stays PENDING

        List<Order> pending = orderService.listAllOrders(OrderStatus.PENDING);
        List<Order> processing = orderService.listAllOrders(OrderStatus.PROCESSING);

        assertThat(pending).hasSize(1);
        assertThat(processing).hasSize(1);
    }

    @Test
    @DisplayName("Should cancel order when PENDING")
    void cancelOrder_succeedsWhenPending() {
        Order created = orderService.createOrder(createSampleRequest());
        Optional<Order> cancelled = orderService.cancelOrder(created.getId());

        assertThat(cancelled).isPresent();
        assertThat(cancelled.get().getStatus()).isEqualTo(OrderStatus.CANCELLED);
    }

    @Test
    @DisplayName("Should throw when cancelling non-PENDING order")
    void cancelOrder_throwsWhenNotPending() {
        Order created = orderService.createOrder(createSampleRequest());
        orderService.updateOrderStatus(created.getId(), OrderStatus.PROCESSING);

        assertThatThrownBy(() -> orderService.cancelOrder(created.getId()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("PENDING");
    }

    @Test
    @DisplayName("Background job promotes PENDING to PROCESSING")
    void promotePendingToProcessing_works() {
        Order o1 = orderService.createOrder(createSampleRequest());
        Order o2 = orderService.createOrder(createSampleRequest());

        int count = orderService.promotePendingToProcessing();

        assertThat(count).isEqualTo(2);
        assertThat(orderService.getOrderById(o1.getId()).orElseThrow().getStatus()).isEqualTo(OrderStatus.PROCESSING);
        assertThat(orderService.getOrderById(o2.getId()).orElseThrow().getStatus()).isEqualTo(OrderStatus.PROCESSING);
    }
}
