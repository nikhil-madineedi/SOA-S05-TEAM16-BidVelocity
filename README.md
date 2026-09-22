# BidVelocity PaymentService

Spring Boot 4.1.1 + Java 21 + MySQL + JPA + JWT + Swagger + Eureka.

## Main APIs

POST /auth/login
GET /payments
GET /payments/{paymentId}
GET /payments/auction/{auctionId}
GET /payments/winner/{winnerId}
POST /payments
PUT /payments/{paymentId}
DELETE /payments/{paymentId}

## Run

1. Create/update MySQL credentials in `application.properties`.
2. Make sure Eureka Server is running at `http://localhost:8761`.
3. Run `PaymentServiceApplication`.
4. Open Swagger at `http://localhost:2196/swagger-ui.html`.
5. Call POST `/auth/login` with any non-empty username/password.
6. Copy the returned JWT.
7. In Swagger click Authorize and enter `Bearer <token>`.
8. Use the payment CRUD APIs.

The demo `/auth/login` only demonstrates JWT issuance. In the full microservice architecture,
a dedicated Auth Service should authenticate users and issue the token; PaymentService should
validate the token.
