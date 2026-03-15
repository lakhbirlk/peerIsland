# Order Processing System

A Java backend for an E-commerce Order Processing System built with Spring Boot. Supports order creation, retrieval, status updates, listing with filters, and cancellation.

## Requirements Met

| Requirement | Implementation |
|-------------|----------------|
| Create an order | `POST /api/orders` – accepts multiple items per order |
| Retrieve order details | `GET /api/orders/{orderId}` |
| Update order status | `PATCH /api/orders/{orderId}/status` – PENDING, PROCESSING, SHIPPED, DELIVERED |
| Background job | Scheduled task promotes PENDING → PROCESSING every 5 minutes |
| List all orders | `GET /api/orders` – optional `?status=` filter |
| Cancel order | `POST /api/orders/{orderId}/cancel` – only when status is PENDING |

## Tech Stack

- **Java 17**
- **Spring Boot 3.2**
- **Maven**

## Prerequisites

- JDK 17+
- Maven 3.6+

## Build & Run

```bash
# Build
mvn clean package -DskipTests

# Run
mvn spring-boot:run
```

The API runs on `http://localhost:8080`.

## API Documentation (Swagger)

Once the application is running:
- **Swagger UI**: http://localhost:8080/swagger-ui.html
- **OpenAPI JSON**: http://localhost:8080/v3/api-docs

## API Reference

### Create Order
```http
POST /api/orders
Content-Type: application/json

{
  "customerId": "CUST-001",
  "items": [
    {
      "productId": "P1",
      "productName": "Widget",
      "quantity": 2,
      "unitPrice": 19.99
    }
  ]
}
```

### Get Order
```http
GET /api/orders/{orderId}
```

### Update Status
```http
PATCH /api/orders/{orderId}/status
Content-Type: application/json

{
  "status": "SHIPPED"
}
```

### List Orders
```http
GET /api/orders              # All orders
GET /api/orders?status=PENDING   # Filter by status
```

### Cancel Order
```http
POST /api/orders/{orderId}/cancel
```

## Running Tests

```bash
mvn test
```

## Documentation

- **[documentation.html](documentation.html)** — High Level Design (HLD) and Low Level Design (LLD) in a single HTML file (open in a browser; includes Mermaid diagrams).

## Project Structure

```
src/main/java/com/peerisland/order/
├── OrderProcessingApplication.java
├── controller/OrderController.java
├── dto/CreateOrderRequest.java, UpdateStatusRequest.java
├── exception/GlobalExceptionHandler.java
├── model/Order.java, OrderItem.java, OrderStatus.java
├── scheduler/OrderStatusScheduler.java
└── service/OrderService.java
```
