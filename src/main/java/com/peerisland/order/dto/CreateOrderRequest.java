package com.peerisland.order.dto;

import com.peerisland.order.model.OrderItem;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import java.util.List;

public class CreateOrderRequest {

    @NotBlank(message = "Customer ID is required")
    private String customerId;

    @NotEmpty(message = "Order must contain at least one item")
    @Valid
    private List<OrderItem> items;

    public CreateOrderRequest() {}

    public CreateOrderRequest(String customerId, List<OrderItem> items) {
        this.customerId = customerId;
        this.items = items;
    }

    public static CreateOrderRequestBuilder builder() {
        return new CreateOrderRequestBuilder();
    }

    public static class CreateOrderRequestBuilder {
        private String customerId;
        private List<OrderItem> items;

        public CreateOrderRequestBuilder customerId(String customerId) { this.customerId = customerId; return this; }
        public CreateOrderRequestBuilder items(List<OrderItem> items) { this.items = items; return this; }
        public CreateOrderRequest build() { return new CreateOrderRequest(customerId, items); }
    }

    public String getCustomerId() { return customerId; }
    public void setCustomerId(String customerId) { this.customerId = customerId; }
    public List<OrderItem> getItems() { return items; }
    public void setItems(List<OrderItem> items) { this.items = items; }
}
