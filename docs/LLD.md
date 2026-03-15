# Low Level Design (LLD) — Order Processing System

## 1. Package Structure

```
com.peerisland.order
├── OrderProcessingApplication.java    # Entry point, @EnableScheduling
├── config/
│   └── OpenApiConfig.java              # Swagger/OpenAPI bean
├── controller/
│   └── OrderController.java            # REST endpoints
├── dto/
│   ├── CreateOrderRequest.java         # Request body for create
│   └── UpdateStatusRequest.java        # Request body for status update
├── exception/
│   └── GlobalExceptionHandler.java     # @RestControllerAdvice
├── model/
│   ├── Order.java                      # Order entity
│   ├── OrderItem.java                  # Line item
│   └── OrderStatus.java                # Enum
├── scheduler/
│   └── OrderStatusScheduler.java       # @Scheduled job
└── service/
    └── OrderService.java               # Business logic + storage
```

---

## 2. Class Diagram

```mermaid
classDiagram
    class OrderController {
        -OrderService orderService
        +createOrder(CreateOrderRequest) ResponseEntity~Order~
        +getOrder(String) ResponseEntity~Order~
        +updateOrderStatus(String, UpdateStatusRequest) ResponseEntity~Order~
        +listOrders(OrderStatus) ResponseEntity~List~Order~~
        +cancelOrder(String) ResponseEntity
    }
    class OrderService {
        -ConcurrentHashMap~String,Order~ orderStore
        -AtomicLong orderSequence
        +createOrder(CreateOrderRequest) Order
        +getOrderById(String) Optional~Order~
        +updateOrderStatus(String, OrderStatus) Optional~Order~
        +listAllOrders(OrderStatus) List~Order~
        +cancelOrder(String) Optional~Order~
        +promotePendingToProcessing() int
    }
    class Order {
        -String id
        -String customerId
        -OrderStatus status
        -List~OrderItem~ items
        -Instant createdAt
        -Instant updatedAt
        +getTotalAmount() BigDecimal
        +OrderBuilder builder()
    }
    class OrderItem {
        -String productId
        -String productName
        -Integer quantity
        -BigDecimal unitPrice
        +getTotalPrice() BigDecimal
        +OrderItemBuilder builder()
    }
    class OrderStatus {
        <<enumeration>>
        PENDING
        PROCESSING
        SHIPPED
        DELIVERED
        CANCELLED
    }
    class CreateOrderRequest {
        -String customerId
        -List~OrderItem~ items
    }
    class UpdateStatusRequest {
        -OrderStatus status
    }
    class OrderStatusScheduler {
        -OrderService orderService
        +promotePendingOrdersToProcessing() void
    }
    class GlobalExceptionHandler {
        +handleValidationErrors(MethodArgumentNotValidException) ResponseEntity
        +handleIllegalState(IllegalStateException) ResponseEntity
    }
    class ErrorResponse {
        +String message
    }

    OrderController --> OrderService : uses
    OrderController --> CreateOrderRequest : accepts
    OrderController --> UpdateStatusRequest : accepts
    OrderController ..> ErrorResponse : returns on error
    OrderService --> Order : creates/returns
    OrderService --> CreateOrderRequest : accepts
    Order "1" *-- "0..*" OrderItem : contains
    Order --> OrderStatus : has
    OrderStatusScheduler --> OrderService : calls
    GlobalExceptionHandler ..> ErrorResponse : returns
```

---

## 3. Domain Model (Detailed)

### 3.1 Order

| Field | Type | Description |
|-------|------|-------------|
| id | String | Unique identifier, format `ORD-{seq}-{uuid8}` |
| customerId | String | Customer placing the order |
| status | OrderStatus | Current lifecycle status |
| items | List\<OrderItem\> | Line items (productId, name, quantity, unitPrice) |
| createdAt | Instant | Creation timestamp |
| updatedAt | Instant | Last update timestamp |

**Derived:** `getTotalAmount()` — sum of each item’s (quantity × unitPrice).

**Constructors:** no-arg, (id, customerId), full-arg. **Builder:** `Order.builder()`.

---

### 3.2 OrderItem

| Field | Type | Validation | Description |
|-------|------|------------|-------------|
| productId | String | @NotBlank | Product identifier |
| productName | String | @NotBlank | Display name |
| quantity | Integer | @NotNull, @Min(1) | Quantity ordered |
| unitPrice | BigDecimal | @NotNull, @Min(0) | Price per unit |

**Derived:** `getTotalPrice()` = unitPrice × quantity.

**Builder:** `OrderItem.builder()`.

---

### 3.3 OrderStatus (Enum)

| Value | Meaning |
|-------|--------|
| PENDING | Just created; eligible for cancel; promoted to PROCESSING by scheduler |
| PROCESSING | Being fulfilled |
| SHIPPED | Dispatched |
| DELIVERED | Received by customer |
| CANCELLED | Cancelled (only from PENDING) |

---

## 4. DTOs (Data Transfer Objects)

### 4.1 CreateOrderRequest

| Field | Type | Validation | Description |
|-------|------|------------|-------------|
| customerId | String | @NotBlank | Customer ID |
| items | List\<OrderItem\> | @NotEmpty, @Valid | At least one item; each item validated |

Used in: `POST /api/orders`.

---

### 4.2 UpdateStatusRequest

| Field | Type | Validation | Description |
|-------|------|------------|-------------|
| status | OrderStatus | @NotNull | New status |

Used in: `PATCH /api/orders/{orderId}/status`.

---

### 4.3 ErrorResponse (Controller / Exception Handler)

| Field | Type | Description |
|-------|------|-------------|
| message | String | Error message (validation or business rule) |

Returned as JSON on 400 (and similar) responses.

---

## 5. Component Specifications

### 5.1 OrderController

| Method | HTTP | Path | Request | Response | Notes |
|--------|------|------|---------|----------|--------|
| createOrder | POST | /api/orders | CreateOrderRequest (body) | 201 + Order | @Valid on body |
| getOrder | GET | /api/orders/{orderId} | — | 200 + Order / 404 | Path variable orderId |
| updateOrderStatus | PATCH | /api/orders/{orderId}/status | UpdateStatusRequest (body) | 200 + Order / 404 | Path variable orderId |
| listOrders | GET | /api/orders | status (query, optional) | 200 + List\<Order\> | Filter by status |
| cancelOrder | POST | /api/orders/{orderId}/cancel | — | 200 + Order / 400 / 404 | 400 if not PENDING |

**Dependency:** `OrderService` (constructor-injected).

**Error handling:** Cancel throws `IllegalStateException` when status ≠ PENDING → caught in controller, returns 400 + ErrorResponse.

---

### 5.2 OrderService

**Storage:** `ConcurrentHashMap<String, Order> orderStore`, `AtomicLong orderSequence`.

| Method | Behavior |
|--------|----------|
| createOrder(request) | Generate orderId (`ORD-{sequence}-{uuid8}`), build Order (PENDING, createdAt/updatedAt = now), put in store, return Order. |
| getOrderById(orderId) | Return `Optional.ofNullable(orderStore.get(orderId))`. |
| updateOrderStatus(orderId, newStatus) | `orderStore.computeIfPresent(orderId, (id, order) -> new Order(..., newStatus, ..., updatedAt=now))`. Return Optional of updated order or empty. |
| listAllOrders(statusFilter) | Stream values; if statusFilter != null filter by status; sort by createdAt desc; return list. |
| cancelOrder(orderId) | If absent return empty. If status != PENDING throw IllegalStateException. Else return updateOrderStatus(orderId, CANCELLED). |
| promotePendingToProcessing() | For each order in store, if status == PENDING call updateOrderStatus(id, PROCESSING); return count of updated. |

**Thread safety:** All access to `orderStore` and `orderSequence` is thread-safe (ConcurrentHashMap, AtomicLong).

---

### 5.3 OrderStatusScheduler

| Method | Schedule | Behavior |
|--------|----------|----------|
| promotePendingOrdersToProcessing() | @Scheduled(fixedRate = 5 * 60 * 1000) (5 min) | Call `orderService.promotePendingToProcessing()`, log count if > 0. |

**Dependency:** `OrderService` (constructor-injected).

---

### 5.4 GlobalExceptionHandler

| Handler | Exception | HTTP | Response body |
|---------|-----------|------|----------------|
| handleValidationErrors | MethodArgumentNotValidException | 400 | ErrorResponse with field errors concatenated |
| handleIllegalState | IllegalStateException | 400 | ErrorResponse(ex.getMessage()) |

**ErrorResponse:** record with single field `message`.

---

## 6. Sequence Diagrams (Detailed)

### 6.1 Create Order (with validation)

```mermaid
sequenceDiagram
    participant Client
    participant OrderController
    participant Validator
    participant OrderService
    participant Store

    Client->>OrderController: POST /api/orders
    OrderController->>Validator: @Valid CreateOrderRequest
    alt Validation failure
        Validator-->>GlobalExceptionHandler: MethodArgumentNotValidException
        GlobalExceptionHandler-->>Client: 400 + ErrorResponse
    else Valid
        OrderController->>OrderService: createOrder(request)
        OrderService->>OrderService: orderId = "ORD-" + sequence + "-" + uuid8
        OrderService->>OrderService: Order.builder().id().customerId().status(PENDING).items().createdAt().updatedAt().build()
        OrderService->>Store: put(orderId, order)
        OrderService-->>OrderController: Order
        OrderController-->>Client: 201 + Order
    end
```

### 6.2 Cancel Order (success vs invalid state)

```mermaid
sequenceDiagram
    participant Client
    participant OrderController
    participant OrderService
    participant Store

    Client->>OrderController: POST /api/orders/{id}/cancel
    OrderController->>OrderService: cancelOrder(orderId)
    OrderService->>Store: get(orderId)
    Store-->>OrderService: order

    alt order == null
        OrderService-->>OrderController: Optional.empty()
        OrderController-->>Client: 404
    else order.status != PENDING
        OrderService->>OrderService: throw IllegalStateException
        OrderController->>OrderController: catch → 400 + ErrorResponse
        OrderController-->>Client: 400 + ErrorResponse
    else order.status == PENDING
        OrderService->>OrderService: updateOrderStatus(orderId, CANCELLED)
        OrderService->>Store: computeIfPresent → CANCELLED
        OrderService-->>OrderController: Optional.of(updatedOrder)
        OrderController-->>Client: 200 + Order
    end
```

---

## 7. Data Structures

### 7.1 Order ID format

- Pattern: `ORD-{sequence}-{uuid8}`
- Sequence: `AtomicLong`, incremented per create.
- uuid8: first 8 characters of UUID for extra uniqueness.

### 7.2 In-memory store

- **Type:** `ConcurrentHashMap<String, Order>`
- **Key:** orderId (String)
- **Value:** Order (mutable only via OrderService; updates create new Order instance and replace in map).

---

## 8. Configuration

### 8.1 OpenApiConfig

- **Bean:** `OpenAPI` with title "Order Processing API", description, version "1.0.0".
- **Effect:** Populates Swagger UI and `/v3/api-docs`.

### 8.2 application.properties

- `server.port=8080`
- `springdoc.api-docs.path=/v3/api-docs`
- `springdoc.swagger-ui.path=/swagger-ui.html`

---

## 9. Index of Source Files

| File | Responsibility |
|------|----------------|
| OrderProcessingApplication.java | Bootstrap; @EnableScheduling |
| OpenApiConfig.java | OpenAPI/Swagger info |
| OrderController.java | REST API; delegates to OrderService |
| CreateOrderRequest.java | DTO for create; validation |
| UpdateStatusRequest.java | DTO for status update; validation |
| Order.java | Domain entity; builder; getTotalAmount() |
| OrderItem.java | Line item; validation; getTotalPrice(); builder |
| OrderStatus.java | Status enum |
| OrderService.java | Business logic; order store; ID generation |
| OrderStatusScheduler.java | Every 5 min: PENDING → PROCESSING |
| GlobalExceptionHandler.java | Validation and IllegalState → 400 + ErrorResponse |

This LLD, together with the HLD, describes the system and code structure for implementation and maintenance.
