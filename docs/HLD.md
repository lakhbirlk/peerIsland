# High Level Design (HLD) — Order Processing System

## 1. System Overview

The **Order Processing System** is a backend service for an E-commerce platform. It allows customers to place orders with multiple items, track order status, and perform basic order management (list, update status, cancel). A background job automatically promotes PENDING orders to PROCESSING every 5 minutes.

### 1.1 Goals

- Create orders with multiple line items
- Retrieve order details by ID
- Update order status (PENDING → PROCESSING → SHIPPED → DELIVERED)
- List orders with optional status filter
- Cancel orders only when status is PENDING
- Automatically move PENDING orders to PROCESSING on a schedule

---

## 2. System Context

```mermaid
flowchart LR
    subgraph External
        Client[Client / Frontend]
    end
    subgraph Order Processing System
        API[REST API]
        API --> Service[Order Service]
        Service --> Store[In-Memory Store]
        Scheduler[Background Scheduler] --> Service
    end
    Client -->|HTTP/JSON| API
```

**Actors:**

| Actor | Description |
|-------|-------------|
| **Client** | Any consumer of the API (web app, mobile app, other services) |
| **Background Scheduler** | Internal; runs every 5 minutes to promote PENDING → PROCESSING |

---

## 3. Architecture

### 3.1 Layered Architecture

```
┌─────────────────────────────────────────────────────────┐
│                    REST API Layer                        │
│  (OrderController — HTTP endpoints, validation)         │
└───────────────────────────┬─────────────────────────────┘
                            │
┌───────────────────────────▼─────────────────────────────┐
│                   Business Logic Layer                   │
│  (OrderService — create, get, update, list, cancel)       │
└───────────────────────────┬─────────────────────────────┘
                            │
┌───────────────────────────▼─────────────────────────────┐
│                    Data / Storage Layer                  │
│  (ConcurrentHashMap — in-memory order store)             │
└─────────────────────────────────────────────────────────┘

┌─────────────────────────────────────────────────────────┐
│              Cross-Cutting / Infrastructure              │
│  Scheduler (promote PENDING→PROCESSING)                  │
│  GlobalExceptionHandler, OpenAPI (Swagger)              │
└─────────────────────────────────────────────────────────┘
```

### 3.2 Component Diagram

```mermaid
flowchart TB
    subgraph Presentation
        OrderController[OrderController]
    end
    subgraph Application
        OrderService[OrderService]
        OrderStatusScheduler[OrderStatusScheduler]
    end
    subgraph Domain
        Order[Order]
        OrderItem[OrderItem]
        OrderStatus[OrderStatus]
    end
    subgraph DTOs
        CreateOrderRequest[CreateOrderRequest]
        UpdateStatusRequest[UpdateStatusRequest]
    end
    subgraph Infrastructure
        GlobalExceptionHandler[GlobalExceptionHandler]
        OpenApiConfig[OpenApiConfig]
    end
    subgraph Storage
        OrderStore[ConcurrentHashMap Order Store]
    end

    OrderController --> OrderService
    OrderController --> CreateOrderRequest
    OrderController --> UpdateStatusRequest
    OrderStatusScheduler --> OrderService
    OrderService --> Order
    OrderService --> OrderStore
    Order --> OrderItem
    Order --> OrderStatus
```

---

## 4. Data Flow

### 4.1 Create Order

```mermaid
sequenceDiagram
    participant Client
    participant OrderController
    participant OrderService
    participant Store

    Client->>OrderController: POST /api/orders (customerId, items[])
    OrderController->>OrderController: Validate request
    OrderController->>OrderService: createOrder(request)
    OrderService->>OrderService: Generate orderId, build Order (PENDING)
    OrderService->>Store: put(orderId, order)
    OrderService-->>OrderController: Order
    OrderController-->>Client: 201 Created + Order
```

### 4.2 Get Order

```mermaid
sequenceDiagram
    participant Client
    participant OrderController
    participant OrderService
    participant Store

    Client->>OrderController: GET /api/orders/{orderId}
    OrderController->>OrderService: getOrderById(orderId)
    OrderService->>Store: get(orderId)
    Store-->>OrderService: Order or null
    OrderService-->>OrderController: Optional<Order>
    OrderController-->>Client: 200 OK + Order or 404
```

### 4.3 Background Job (PENDING → PROCESSING)

```mermaid
sequenceDiagram
    participant Scheduler
    participant OrderService
    participant Store

    loop Every 5 minutes
        Scheduler->>OrderService: promotePendingToProcessing()
        OrderService->>Store: values() — iterate orders
        loop For each PENDING order
            OrderService->>OrderService: updateOrderStatus(id, PROCESSING)
            OrderService->>Store: computeIfPresent — update
        end
        OrderService-->>Scheduler: count updated
    end
```

---

## 5. API Overview

| Method | Endpoint | Purpose |
|--------|----------|---------|
| POST | `/api/orders` | Create order (body: customerId, items[]) |
| GET | `/api/orders/{orderId}` | Get order by ID |
| GET | `/api/orders?status={status}` | List orders (optional filter) |
| PATCH | `/api/orders/{orderId}/status` | Update status (body: status) |
| POST | `/api/orders/{orderId}/cancel` | Cancel order (only if PENDING) |

**Order status values:** `PENDING`, `PROCESSING`, `SHIPPED`, `DELIVERED`, `CANCELLED`

---

## 6. Key Design Decisions

| Decision | Rationale |
|----------|------------|
| In-memory store (ConcurrentHashMap) | Simplicity; no DB dependency. Replaceable with a repository interface for persistence. |
| Status enum | Fixed lifecycle; cancel only from PENDING keeps rules explicit. |
| Scheduled job (fixed rate 5 min) | Requirement: automatically move PENDING → PROCESSING on a timer. |
| REST + JSON | Standard, easy for clients; Swagger for documentation. |
| Global exception handler | Consistent error responses (validation, illegal state). |

---

## 7. Non-Functional Considerations

- **Concurrency:** Order store is `ConcurrentHashMap`; service methods are safe for concurrent access.
- **Scalability:** Single JVM; horizontal scaling would require shared persistence and idempotency considerations.
- **Documentation:** OpenAPI/Swagger at `/swagger-ui.html` and `/v3/api-docs`.

---

## 8. Future Extension Points

- Replace in-memory store with a database (e.g. JPA repository).
- Add authentication/authorization (e.g. Spring Security).
- Publish domain events (order created, status changed) for downstream systems.
- Add idempotency keys for create/update to support retries safely.
