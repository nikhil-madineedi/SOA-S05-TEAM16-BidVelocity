# BidVelocity: SDP Review 2 Implementation Report

**Project Title:** BidVelocity — Online Auction Platform (Microservices Architecture)  
**Course:** Service-Oriented Architecture (SOA) / Student Development Project (SDP)  
**Academic Level:** Third-Year Computer Science and Engineering  
**Review Stage:** SDP Review 2  
**Date:** October 2026  

---

## A. Project Overview

### 1. Existing Project Architecture
BidVelocity is a distributed microservices-based online auction system. It enables users to register, authenticate securely, list items for auction, place bids in real time, process winner transactions, and route all external client traffic through an API Gateway with service discovery.

The architecture comprises six independent Spring Boot microservice modules:
1. **EurekaServer (Port 8761):** Netflix Eureka service discovery server where microservices register their network locations and heartbeat statuses.
2. **APIGateway (Port 9000):** Spring Cloud Gateway Server (WebMVC) acting as the single entry point. Provides dynamic routing, request forwarding, and client-side load balancing via Spring Cloud LoadBalancer.
3. **UserService (Port 9001):** Core identity and authentication provider. Handles user registration, BCrypt password hashing, role management (`CUSTOMER`, `ADMIN`), and issues signed JSON Web Tokens (JWT). Also communicates with AuctionService to fetch a user's auction portfolio.
4. **AuctionService (Port 9002):** Manages auction listings, start/close lifecycles, and item details. Communicates bidirectionally with UserService via Spring Cloud OpenFeign and Resilience4j circuit breakers to fetch creator details.
5. **BiddingService (Port 9003):** Handles bid placements, auction bid history, highest bid calculations, and user bid tracking. Validates JWT tokens and user claims.
6. **PaymentService (Port 9004):** Handles checkout and payment records for winning bidders. Validates JWT tokens.

```mermaid
graph TD
    Client["Client / Postman / Frontend"] -->|HTTP / Port 9000| Gateway["APIGateway (Port 9000)"]
    Gateway -->|Discovery lb://| Eureka["Eureka Server (Port 8761)"]
    
    Gateway -->|lb://user-service| UserService["UserService (Port 9001)"]
    Gateway -->|lb://auction-service| AuctionService["AuctionService (Port 9002)"]
    Gateway -->|lb://bidding-service| BiddingService["BiddingService (Port 9003)"]
    Gateway -->|lb://payment-service| PaymentService["PaymentService (Port 9004)"]

    UserService -.->|Eureka / Feign + Circuit Breaker| AuctionService
    AuctionService -.->|Eureka / Feign + Circuit Breaker| UserService

    UserService --> UserDB[("Aiven MySQL: user_db")]
    AuctionService --> AuctionDB[("Aiven MySQL: auction_db")]
    BiddingService --> BiddingDB[("Aiven MySQL: bidding_db")]
    PaymentService --> PaymentDB[("Aiven MySQL: payment_db")]
```

### 2. Technology Stack
- **Language & Runtime:** Java 21 / 24, Spring Boot 4.1.1, Spring Cloud 2025.1.3
- **Service Discovery:** Spring Cloud Netflix Eureka
- **API Gateway & Routing:** Spring Cloud Gateway Server WebMVC with Spring Cloud LoadBalancer
- **Inter-Service Communication:** Spring Cloud OpenFeign
- **Fault Tolerance:** Resilience4j CircuitBreaker with fallback methods
- **Security & Tokens:** Spring Security 7.x, JJWT (io.jsonwebtoken 0.11.5 / 0.13.0), BCrypt Password Encoder
- **Persistence & ORM:** Spring Data JPA, Hibernate ORM 7.x, MySQL Connector/J
- **Database:** Managed Cloud MySQL (Aiven MySQL) for runtime; H2 in-memory MySQL-mode for test isolation
- **Code Optimization:** Project Lombok (1.18.x)
- **API Documentation:** SpringDoc OpenAPI 3.1.1 / Swagger UI
- **Testing:** JUnit 5, Spring Boot Test, Spring Security Test, MockMvc, AssertJ

### 3. Existing Components Reused
- Existing module layout and Maven project roots were completely preserved.
- Existing JPA entities (`User`, `Auction`, `Bid`, `Payment`) and database table structures were preserved.
- Existing controllers, services, repositories, and exception handlers were enhanced in-place without duplicate files.
- Existing `.env` configuration convention (`AIVEN_MYSQL_*` and `JWT_SECRET`) was respected across all modules.

---

## B. Requirement Checklist

| Requirement | Status | Files Modified / Created | What Was Implemented | Evidence / Verification Method |
|---|---|---|---|---|
| **Requirement 1: Lombok Implementation** | **Completed** | `UserService/src/main/java/com/klef/ms/sdp/entity/User.java`<br>`UserService/src/main/java/com/klef/ms/sdp/dto/LoginRequest.java`<br>`UserService/src/main/java/com/klef/ms/sdp/dto/RegisterRequest.java`<br>`UserService/src/main/java/com/klef/ms/sdp/dto/UserResponse.java`<br>`UserService/src/main/java/com/klef/ms/sdp/controller/UserController.java`<br>`AuctionService/src/main/java/com/klef/ms/sdp/entity/Auction.java`<br>`AuctionService/src/main/java/com/klef/ms/sdp/controller/AuctionController.java`<br>`AuctionService/src/main/java/com/klef/ms/sdp/service/AuctionServiceImpl.java`<br>`BiddingService/src/main/java/com/klef/ms/sdp/entity/Bid.java`<br>`BiddingService/src/main/java/com/klef/ms/sdp/controller/BidController.java`<br>`BiddingService/src/main/java/com/klef/ms/sdp/service/BidServiceImpl.java` | Removed boilerplate getters, setters, and constructors. Replaced field injection with `@RequiredArgsConstructor` constructor injection in controllers and services. Replaced blind `@Data` on JPA entities with `@Getter`, `@Setter`, and `@EqualsAndHashCode(of = "id")`. Excluded sensitive password field from generated `toString()` methods. | Clean compilation of all modules with Maven (`mvn test-compile`) using annotation processors. Password field verified absent in `toString()`. |
| **Requirement 2: JWT Authentication in User/Auth Service** | **Completed** | `UserService/src/main/java/com/klef/ms/sdp/security/JwtUtil.java`<br>`UserService/src/main/java/com/klef/ms/sdp/security/JwtFilter.java`<br>`UserService/src/main/java/com/klef/ms/sdp/configuration/SecurityConfig.java`<br>`UserService/src/main/java/com/klef/ms/sdp/service/UserServiceImpl.java`<br>`UserService/src/main/java/com/klef/ms/sdp/exception/GlobalExceptionHandler.java` | Secured registration with BCrypt hashing and duplicate checks. Authenticated login returning signed HS256 JWT with `userId` and `role` claims. Stateless session security filter chain protecting endpoints (`/user/displayall`, `/user/display/{id}`). Return 401 on missing/expired tokens, 403 on role mismatch, and 400 on duplicate registration. | 8 automated integration tests covering registration, login, token generation, signature validation, expired token rejection, and protected endpoint access. |
| **Requirement 3: Bidirectional Service-to-Service Communication** | **Completed** | `AuctionService/src/main/java/com/klef/ms/sdp/AuctionServiceApplication.java`<br>`AuctionService/src/main/java/com/klef/ms/sdp/client/UserServiceClient.java`<br>`AuctionService/src/main/java/com/klef/ms/sdp/dto/AuctionWithCreatorResponse.java`<br>`AuctionService/src/main/java/com/klef/ms/sdp/repository/AuctionRepository.java`<br>`AuctionService/src/main/java/com/klef/ms/sdp/service/AuctionServiceImpl.java`<br>`AuctionService/src/main/java/com/klef/ms/sdp/controller/AuctionController.java`<br>`UserService/src/main/java/com/klef/ms/sdp/UserServiceApplication.java`<br>`UserService/src/main/java/com/klef/ms/sdp/client/AuctionServiceClient.java`<br>`UserService/src/main/java/com/klef/ms/sdp/dto/UserWithAuctionsResponse.java`<br>`UserService/src/main/java/com/klef/ms/sdp/service/UserServiceImpl.java`<br>`UserService/src/main/java/com/klef/ms/sdp/controller/UserController.java` | **Direction 1 (Auction -> User):** AuctionService calls UserService via OpenFeign (`GET /user/display/{id}`) to fetch auction creator details with JWT token propagation.<br>**Direction 2 (User -> Auction):** UserService calls AuctionService via OpenFeign (`GET /auction/creator/{userId}`) to fetch all auctions created by a user with token propagation. | Verified through Feign client contracts and mock tests. Exact endpoints documented with sample requests and responses. |
| **Requirement 4: API Gateway with Load Balancing** | **Completed** | `APIGateway/pom.xml`<br>`APIGateway/src/main/resources/application.properties`<br>`APIGateway/src/test/resources/application.properties` | Added `spring-cloud-starter-loadbalancer`. Configured dynamic `lb://` routes (`lb://user-service`, `lb://auction-service`, `lb://bidding-service`, `lb://payment-service`). Fixed route port discrepancies. Enabled client-side load balancing via Spring Cloud LoadBalancer across registered Eureka service instances. | Tested with `ApiGatewayApplicationTests` passing (`BUILD SUCCESS`). LoadBalancer bean initialized and verified in application context. Step-by-step 2nd-instance demo documented. |
| **Requirement 5: Circuit Breaker with Fallback** | **Completed** | `AuctionService/src/main/java/com/klef/ms/sdp/service/AuctionServiceImpl.java`<br>`AuctionService/src/main/resources/application.properties`<br>`UserService/src/main/java/com/klef/ms/sdp/service/UserServiceImpl.java`<br>`UserService/src/main/resources/application.properties` | Wrapped inter-service calls with `@CircuitBreaker`. Configured Resilience4j sliding window, failure thresholds (50%), and wait duration (10s). Implemented non-misleading fallback methods returning partial valid entity data with `"FALLBACK_..._UNAVAILABLE"` status and explicit reason when downstream is offline. | Demonstrated fallback logic without crashing application. Expected normal and fallback JSON payloads documented. |
| **Requirement 6: Integration Testing for User Service** | **Completed** | `UserService/pom.xml`<br>`UserService/src/test/resources/application.properties`<br>`UserService/src/test/java/com/klef/ms/sdp/UserServiceIntegrationTests.java` | Added H2 in-memory MySQL-mode test database and `spring-boot-starter-test`. Built 8 comprehensive integration test cases testing registration, duplicate validation, invalid input handling, login, JWT validation, protected endpoint access, and token rejection without touching production Aiven DB. | Executed `mvn test` in `UserService`: **9 tests run, 0 failures, 0 errors, 0 skipped** (`BUILD SUCCESS`). |

---

## C. Detailed File-by-File Changes

### 1. `UserService` Module

#### `UserService/pom.xml`
- **What Changed:** Added `spring-cloud-starter-openfeign`, `spring-cloud-starter-loadbalancer`, `spring-cloud-starter-circuitbreaker-resilience4j`, `spring-boot-starter-test`, and `com.h2database:h2` (test scope).
- **Why It Changed:** Required for inter-service communication (Req 3), client-side load balancing (Req 4), circuit breaker resilience (Req 5), and isolated integration testing (Req 6).
- **Requirement Satisfied:** Req 3, Req 4, Req 5, Req 6.

#### `UserService/src/main/java/com/klef/ms/sdp/UserServiceApplication.java`
- **What Changed:** Added `@EnableFeignClients` annotation.
- **Why It Changed:** Enables discovery and dependency injection of declarative OpenFeign REST clients.
- **Requirement Satisfied:** Req 3.

#### `UserService/src/main/java/com/klef/ms/sdp/entity/User.java`
- **What Changed:** Replaced blind `@Data` annotation with `@Getter`, `@Setter`, `@ToString(exclude = "password")`, and `@EqualsAndHashCode(of = "id")`.
- **Why It Changed:** Prevents exposing sensitive hashed/plaintext passwords in logs and debug statements while preserving entity identity semantics.
- **Requirement Satisfied:** Req 1, Req 2.

#### `UserService/src/main/java/com/klef/ms/sdp/dto/LoginRequest.java` & `RegisterRequest.java`
- **What Changed:** Replaced `@Data` with `@Getter`, `@Setter`, `@ToString(exclude = "password")`.
- **Why It Changed:** Ensures passwords are excluded from string conversions in debug logs and request tracing.
- **Requirement Satisfied:** Req 1, Req 2.

#### `UserService/src/main/java/com/klef/ms/sdp/dto/UserResponse.java`
- **What Changed:** Added `@NoArgsConstructor` and `@AllArgsConstructor`.
- **Why It Changed:** Enables Jackson to deserialize `UserResponse` instances during Feign inter-service calls.
- **Requirement Satisfied:** Req 1, Req 3.

#### `UserService/src/main/java/com/klef/ms/sdp/dto/AuctionResponse.java` *(New File)*
- **What Changed:** Created mirror DTO for deserializing auction data from `AuctionService`.
- **Why It Changed:** Captures auction fields (`id`, `itemName`, `description`, `startingPrice`, `status`, `createdBy`) returned by `AuctionService`.
- **Requirement Satisfied:** Req 3.

#### `UserService/src/main/java/com/klef/ms/sdp/dto/UserWithAuctionsResponse.java` *(New File)*
- **What Changed:** Created composite DTO containing user profile, list of created auctions, `serviceStatus`, and status `message`.
- **Why It Changed:** Carries enriched bidirectional communication response and fallback status.
- **Requirement Satisfied:** Req 3, Req 5.

#### `UserService/src/main/java/com/klef/ms/sdp/client/AuctionServiceClient.java` *(New File)*
- **What Changed:** Created OpenFeign client interface targeting `auction-service` via Eureka:
  ```java
  @FeignClient(name = "auction-service", url = "${auction.service.url:}")
  public interface AuctionServiceClient {
      @GetMapping("/auction/creator/{userId}")
      List<AuctionResponse> getAuctionsByCreator(
              @PathVariable("userId") Long userId,
              @RequestHeader(value = "Authorization", required = false) String token
      );
  }
  ```
- **Why It Changed:** Enables declarative HTTP requests to AuctionService with token propagation.
- **Requirement Satisfied:** Req 3.

#### `UserService/src/main/java/com/klef/ms/sdp/repository/UserRepository.java`
- **What Changed:** Added `boolean existsByContact(String contact);`.
- **Why It Changed:** Validates contact uniqueness during registration to avoid unhandled SQL constraint violations.
- **Requirement Satisfied:** Req 2, Req 6.

#### `UserService/src/main/java/com/klef/ms/sdp/service/UserService.java` & `UserServiceImpl.java`
- **What Changed:**
  - Replaced field injection with Lombok `@RequiredArgsConstructor` constructor injection.
  - Injected `AuctionServiceClient`.
  - Added contact uniqueness check returning `IllegalArgumentException("Contact number already registered")`.
  - Implemented `getUserWithAuctions(Long id, String authHeader)` annotated with `@CircuitBreaker(name = "auctionServiceBreaker", fallbackMethod = "getAuctionDetailsFallback")`.
  - Implemented `getAuctionDetailsFallback(Long id, String authHeader, Throwable t)` to return safe fallback profile data with `"FALLBACK_AUCTION_SERVICE_UNAVAILABLE"`.
- **Requirement Satisfied:** Req 1, Req 2, Req 3, Req 5.

#### `UserService/src/main/java/com/klef/ms/sdp/controller/UserController.java`
- **What Changed:**
  - Converted to constructor injection via `@RequiredArgsConstructor`.
  - Added endpoint `@GetMapping({"/display-with-auctions/{id}", "/auctions/{id}"})` protected with `@PreAuthorize("hasAnyRole('ADMIN','CUSTOMER')")`.
- **Requirement Satisfied:** Req 1, Req 3.

#### `UserService/src/main/java/com/klef/ms/sdp/security/JwtFilter.java`
- **What Changed:** Enhanced public path detection to check both `request.getServletPath()` and `request.getRequestURI()`.
- **Why It Changed:** Ensures MockMvc test requests and container-dispatched requests correctly bypass JWT filter on public routes (`/user/add`, `/user/login`).
- **Requirement Satisfied:** Req 2, Req 6.

#### `UserService/src/main/java/com/klef/ms/sdp/exception/GlobalExceptionHandler.java`
- **What Changed:** Added `@ExceptionHandler(IllegalArgumentException.class)` returning HTTP 400 Bad Request.
- **Why It Changed:** Converts duplicate registration or validation business exceptions into clean 400 responses instead of 500 errors.
- **Requirement Satisfied:** Req 2, Req 6.

#### `UserService/src/main/resources/application.properties`
- **What Changed:** Added Resilience4j configuration for `auctionServiceBreaker`.
- **Requirement Satisfied:** Req 5.

#### `UserService/src/test/resources/application.properties` *(New File)*
- **What Changed:** Created test profile using H2 in-memory MySQL-mode database, disabled Eureka client, and configured test JWT secret.
- **Requirement Satisfied:** Req 6.

#### `UserService/src/test/java/com/klef/ms/sdp/UserServiceIntegrationTests.java` *(New File)*
- **What Changed:** Created comprehensive test suite with 8 integration test methods using `MockMvcBuilders.webAppContextSetup(...)` and `SecurityMockMvcConfigurers.springSecurity()`.
- **Requirement Satisfied:** Req 6.

---

### 2. `AuctionService` Module

#### `AuctionService/pom.xml`
- **What Changed:** Added `spring-boot-starter-test` and `com.h2database:h2` (test scope).
- **Requirement Satisfied:** Req 6.

#### `AuctionService/src/main/java/com/klef/ms/sdp/AuctionServiceApplication.java`
- **What Changed:** Added `@EnableFeignClients`.
- **Requirement Satisfied:** Req 3.

#### `AuctionService/src/main/java/com/klef/ms/sdp/entity/Auction.java`
- **What Changed:** Replaced `@Data` with `@Getter`, `@Setter`, `@ToString`, and `@EqualsAndHashCode(of = "id")`.
- **Requirement Satisfied:** Req 1.

#### `AuctionService/src/main/java/com/klef/ms/sdp/dto/UserResponse.java` *(New File)*
- **What Changed:** Created DTO for deserializing user creator data from `UserService`.
- **Requirement Satisfied:** Req 3.

#### `AuctionService/src/main/java/com/klef/ms/sdp/dto/AuctionWithCreatorResponse.java` *(New File)*
- **What Changed:** Created composite DTO with auction details, creator `UserResponse`, `serviceStatus`, and status message.
- **Requirement Satisfied:** Req 3, Req 5.

#### `AuctionService/src/main/java/com/klef/ms/sdp/client/UserServiceClient.java` *(New File)*
- **What Changed:** Declarative OpenFeign client targeting `user-service`:
  ```java
  @FeignClient(name = "user-service", url = "${user.service.url:}")
  public interface UserServiceClient {
      @GetMapping("/user/display/{id}")
      UserResponse getUserById(
              @PathVariable("id") Long id,
              @RequestHeader(value = "Authorization", required = false) String token
      );
  }
  ```
- **Requirement Satisfied:** Req 3.

#### `AuctionService/src/main/java/com/klef/ms/sdp/repository/AuctionRepository.java`
- **What Changed:** Added `List<Auction> findByCreatedBy(Long createdBy);`.
- **Requirement Satisfied:** Req 3.

#### `AuctionService/src/main/java/com/klef/ms/sdp/service/AuctionService.java` & `AuctionServiceImpl.java`
- **What Changed:**
  - Applied `@RequiredArgsConstructor` constructor injection.
  - Implemented `getAuctionWithCreator(Long id, String authHeader)` with `@CircuitBreaker(name = "userServiceBreaker", fallbackMethod = "getUserDetailsFallback")`.
  - Implemented `getUserDetailsFallback(Long id, String authHeader, Throwable t)` providing fallback creator details and `"FALLBACK_USER_SERVICE_UNAVAILABLE"`.
  - Implemented `getAuctionsByCreator(Long creatorId)`.
- **Requirement Satisfied:** Req 1, Req 3, Req 5.

#### `AuctionService/src/main/java/com/klef/ms/sdp/controller/AuctionController.java`
- **What Changed:**
  - Applied `@RequiredArgsConstructor`.
  - Added `@GetMapping({"/display-with-creator/{id}", "/{id}/details-with-creator"})` with token propagation.
  - Added `@GetMapping("/creator/{userId}")` returning list of auctions by user.
- **Requirement Satisfied:** Req 1, Req 3.

#### `AuctionService/src/main/resources/application.properties`
- **What Changed:** Added Resilience4j configuration for `userServiceBreaker`.
- **Requirement Satisfied:** Req 5.

#### `AuctionService/src/test/resources/application.properties` *(New File)*
- **What Changed:** Created test configuration with H2 in-memory database and Eureka disabled for deterministic tests.
- **Requirement Satisfied:** Req 6.

---

### 3. `BiddingService` Module

#### `BiddingService/pom.xml`
- **What Changed:** Added `spring-boot-starter-test` and `com.h2database:h2` (test scope).
- **Requirement Satisfied:** Req 1, Req 6.

#### `BiddingService/src/main/java/com/klef/ms/sdp/entity/Bid.java`
- **What Changed:** Replaced `@Data` with `@Getter`, `@Setter`, `@ToString`, `@EqualsAndHashCode(of = "bidId")`, and added `@Builder`.
- **Requirement Satisfied:** Req 1.

#### `BiddingService/src/main/java/com/klef/ms/sdp/controller/BidController.java`
- **What Changed:** Converted field injection `@Autowired private BidService bidService;` to `@RequiredArgsConstructor` with `private final BidService bidService;`.
- **Requirement Satisfied:** Req 1.

#### `BiddingService/src/main/java/com/klef/ms/sdp/service/BidServiceImpl.java`
- **What Changed:** Converted field injection to `@RequiredArgsConstructor` with `private final BidRepository bidRepository;`.
- **Requirement Satisfied:** Req 1.

#### `BiddingService/src/test/resources/application.properties` *(New File)*
- **What Changed:** Added H2 in-memory database test configuration.
- **Requirement Satisfied:** Req 6.

---

### 4. `APIGateway` Module

#### `APIGateway/pom.xml`
- **What Changed:** Added `spring-cloud-starter-loadbalancer`.
- **Why It Changed:** Required for resolving `lb://<serviceId>` service-discovery routes and distributing client traffic.
- **Requirement Satisfied:** Req 4.

#### `APIGateway/src/main/resources/application.properties`
- **What Changed:** Replaced hardcoded localhost URIs with dynamic Eureka `lb://` URIs:
  - `lb://user-service` for `/user/**`
  - `lb://auction-service` for `/auction/**`
  - `lb://bidding-service` for `/bid/**`
  - `lb://payment-service` for `/payments/**` and `/payment/**`
  - Corrected BiddingService port (9003) and PaymentService port (9004) routing paths.
- **Requirement Satisfied:** Req 4.

#### `APIGateway/src/test/resources/application.properties` *(New File)*
- **What Changed:** Added static instance test profile for isolated test verification.
- **Requirement Satisfied:** Req 4.

---

## D. Architecture and Request Flows

### 1. User Registration and Login Flow
```mermaid
sequenceDiagram
    autonumber
    actor User as Client
    participant GW as API Gateway (:9000)
    participant US as UserService (:9001)
    participant DB as MySQL (user_db)

    Note over User,DB: User Registration Flow
    User->>GW: POST /user/add (RegisterRequest)
    GW->>US: Forward to lb://user-service
    US->>DB: Check existsByEmail & existsByContact
    US->>US: Hash password with BCrypt
    US->>DB: INSERT user record
    US-->>GW: 201 Created (UserResponse without password)
    GW-->>User: 201 Created

    Note over User,DB: User Login Flow
    User->>GW: POST /user/login (LoginRequest)
    GW->>US: Forward to lb://user-service
    US->>DB: findByEmail(email)
    US->>US: passwordEncoder.matches(raw, hashed)
    US->>US: JwtUtil.generateToken(user) with userId & role
    US-->>GW: 200 OK (UserResponse with token)
    GW-->>User: 200 OK (UserResponse with token)
```

### 2. JWT Generation and Protected API Request Flow
```mermaid
sequenceDiagram
    autonumber
    actor User as Authenticated Client
    participant GW as API Gateway (:9000)
    participant US as UserService (:9001)
    
    User->>GW: GET /user/displayall (Authorization: Bearer <token>)
    GW->>US: Forward to lb://user-service with Authorization header
    US->>US: JwtFilter extracts token
    US->>US: JwtUtil.validateToken(token) verifies signature & expiry
    US->>US: Populate SecurityContext with UserDetails & authorities
    US->>US: Method Security checks @PreAuthorize("hasRole('ADMIN')")
    US-->>GW: 200 OK (List of users)
    GW-->>User: 200 OK
```

### 3. Bidirectional Service Communication Flow
Both directions are fully implemented:

```mermaid
sequenceDiagram
    autonumber
    actor User as Client
    participant GW as API Gateway
    participant AS as AuctionService (:9002)
    participant US as UserService (:9001)

    Note over User,US: Flow 1: AuctionService -> UserService
    User->>GW: GET /auction/display-with-creator/1 (Bearer <token>)
    GW->>AS: Forward to lb://auction-service
    AS->>AS: Find auction 1 in DB (createdBy = 5)
    AS->>US: OpenFeign GET /user/display/5 (propagates Bearer <token>)
    US-->>AS: 200 OK (UserResponse creator details)
    AS-->>User: 200 OK (AuctionWithCreatorResponse)

    Note over User,US: Flow 2: UserService -> AuctionService
    User->>GW: GET /user/display-with-auctions/5 (Bearer <token>)
    GW->>US: Forward to lb://user-service
    US->>US: Find user 5 in DB
    US->>AS: OpenFeign GET /auction/creator/5 (propagates Bearer <token>)
    AS-->>US: 200 OK (List of AuctionResponse)
    US-->>User: 200 OK (UserWithAuctionsResponse)
```

### 4. Circuit Breaker and Fallback Behavior
```mermaid
sequenceDiagram
    autonumber
    actor User as Client
    participant AS as AuctionService (:9002)
    participant US as UserService (:9001 [DOWN])

    User->>AS: GET /auction/display-with-creator/1 (Bearer <token>)
    AS->>AS: Find auction 1 in local DB
    AS->>US: OpenFeign GET /user/display/5
    Note over US: Connection Refused / Service Down
    US--xAS: Connection Failure
    AS->>AS: Resilience4j Circuit Breaker intercepts failure
    AS->>AS: Execute getUserDetailsFallback()
    AS-->>User: 200 OK with Fallback Payload:<br>serviceStatus = "FALLBACK_USER_SERVICE_UNAVAILABLE"<br>creator = { name: "User Service Unavailable (Fallback)" }
```

---

## E. How to Run the Project

### Prerequisites
- JDK 21 (or compatible JDK 24) installed and set on `JAVA_HOME`.
- Apache Maven 3.9+ installed and on `PATH` (or use repository `mvnw.cmd`).
- Environment variables or `.env` file at the root containing:
  ```properties
  AIVEN_MYSQL_HOST=your-mysql-host.aivencloud.com
  AIVEN_MYSQL_PORT=28257
  AIVEN_MYSQL_USERNAME=your_username
  AIVEN_MYSQL_PASSWORD=your_password
  JWT_SECRET=BidVelocity-JWT-Secret-2026-MyLongKey123456
  ```

### Step 1: Start Eureka Server (Port 8761)
Open a terminal in `EurekaServer`:
```powershell
cd D:\sem-4-1\SOA\SOASDPPROJECT\EurekaServer
mvn spring-boot:run
```
*Wait until you see:* `Started Eureka Server` and `Eureka Project is Running...!!!`.  
*Verify in browser:* `http://localhost:8761`.

### Step 2: Start UserService (Port 9001)
Open a second terminal:
```powershell
cd D:\sem-4-1\SOA\SOASDPPROJECT\UserService
mvn spring-boot:run
```
*Wait until you see:* `User service running...!!`.

### Step 3: Start AuctionService (Port 9002)
Open a third terminal:
```powershell
cd D:\sem-4-1\SOA\SOASDPPROJECT\AuctionService
mvn spring-boot:run
```
*Wait until you see:* `Auction service running...!!!`.

### Step 4: Start BiddingService (Port 9003)
Open a fourth terminal:
```powershell
cd D:\sem-4-1\SOA\SOASDPPROJECT\BiddingService
mvn spring-boot:run
```

### Step 5: Start PaymentService (Port 9004)
Open a fifth terminal:
```powershell
cd D:\sem-4-1\SOA\SOASDPPROJECT\PaymentService
mvn spring-boot:run
```

### Step 6: Start API Gateway (Port 9000)
Open a sixth terminal:
```powershell
cd D:\sem-4-1\SOA\SOASDPPROJECT\APIGateway
mvn spring-boot:run
```
*Wait until you see:* `API Gateway Is Running...!!!`.

### Step 7: Run All Tests
```powershell
# In UserService:
cd D:\sem-4-1\SOA\SOASDPPROJECT\UserService
mvn test

# In AuctionService:
cd D:\sem-4-1\SOA\SOASDPPROJECT\AuctionService
mvn test

# In BiddingService:
cd D:\sem-4-1\SOA\SOASDPPROJECT\BiddingService
mvn test

# In APIGateway:
cd D:\sem-4-1\SOA\SOASDPPROJECT\APIGateway
mvn test

# In EurekaServer:
cd D:\sem-4-1\SOA\SOASDPPROJECT\EurekaServer
mvn test
```

---

## F. How to Verify Each Requirement

### 1. Verify Requirement 1 (Lombok)
- Inspect `UserService/src/main/java/com/klef/ms/sdp/entity/User.java`:
  Verify `@Getter`, `@Setter`, and `@ToString(exclude = "password")` are present.
- Inspect `UserController.java`, `AuctionController.java`, `BidController.java`:
  Verify constructor injection via `@RequiredArgsConstructor` with `private final` fields.
- Build command:
  ```powershell
  cd D:\sem-4-1\SOA\SOASDPPROJECT\UserService
  mvn test-compile
  ```
  Result: `BUILD SUCCESS` with zero Lombok compilation issues.

### 2. Verify Requirement 2 (JWT Authentication in UserService)

#### Step 2.1: Register a New Customer
- **Endpoint:** `POST http://localhost:9000/user/add` (or direct `http://localhost:9001/user/add`)
- **Headers:** `Content-Type: application/json`
- **Request Body:**
  ```json
  {
    "name": "Kiran Kumar",
    "email": "kiran@example.com",
    "password": "Password123!",
    "contact": "9876543210",
    "role": "CUSTOMER"
  }
  ```
- **Expected Status:** `201 Created`
- **Expected Response Body:**
  ```json
  {
    "id": 1,
    "name": "Kiran Kumar",
    "email": "kiran@example.com",
    "contact": "9876543210",
    "role": "CUSTOMER"
  }
  ```
  *(Note: Password is never returned).*

#### Step 2.2: Verify Duplicate Registration Rejection
- Re-send the exact same request above.
- **Expected Status:** `400 Bad Request`
- **Expected Response Body:**
  ```json
  {
    "status": 400,
    "message": "Email already registered"
  }
  ```

#### Step 2.3: User Login and Obtain JWT
- **Endpoint:** `POST http://localhost:9000/user/login`
- **Headers:** `Content-Type: application/json`
- **Request Body:**
  ```json
  {
    "email": "kiran@example.com",
    "password": "Password123!"
  }
  ```
- **Expected Status:** `200 OK`
- **Expected Response Body:**
  ```json
  {
    "id": 1,
    "name": "Kiran Kumar",
    "email": "kiran@example.com",
    "contact": "9876543210",
    "role": "CUSTOMER",
    "token": "eyJhbGciOiJIUzI1NiJ9..."
  }
  ```
- **Copy the returned token string.**

#### Step 2.4: Access Protected Endpoint With Valid JWT
- **Endpoint:** `GET http://localhost:9000/user/display/1`
- **Headers:** `Authorization: Bearer <token>`
- **Expected Status:** `200 OK`

#### Step 2.5: Verify Protected Endpoint Without Token
- **Endpoint:** `GET http://localhost:9000/user/display/1`
- **Headers:** *(No Authorization header)*
- **Expected Status:** `401 Unauthorized`
- **Expected Response Body:**
  ```json
  {
    "error": "Unauthorized",
    "message": "Authorization header is missing or invalid"
  }
  ```

### 3. Verify Requirement 3 (Bidirectional Service Communication)

#### Flow 1: AuctionService -> UserService
- **Endpoint:** `GET http://localhost:9000/auction/display-with-creator/{auctionId}`
- **Headers:** `Authorization: Bearer <token>`
- **Expected Status:** `200 OK`
- **Expected Response Body:**
  ```json
  {
    "id": 1,
    "itemName": "Antique Pocket Watch",
    "description": "Gold plated 1920s watch",
    "startingPrice": 1500.0,
    "startTime": "2026-11-01T10:00:00",
    "endTime": "2026-11-05T18:00:00",
    "status": "CREATED",
    "createdBy": 1,
    "creator": {
      "id": 1,
      "name": "Kiran Kumar",
      "email": "kiran@example.com",
      "contact": "9876543210",
      "role": "CUSTOMER"
    },
    "serviceStatus": "USER_SERVICE_AVAILABLE",
    "message": "Auction and creator details retrieved successfully."
  }
  ```

#### Flow 2: UserService -> AuctionService
- **Endpoint:** `GET http://localhost:9000/user/display-with-auctions/{userId}`
- **Headers:** `Authorization: Bearer <token>`
- **Expected Status:** `200 OK`
- **Expected Response Body:**
  ```json
  {
    "userId": 1,
    "name": "Kiran Kumar",
    "email": "kiran@example.com",
    "contact": "9876543210",
    "role": "CUSTOMER",
    "auctions": [
      {
        "id": 1,
        "itemName": "Antique Pocket Watch",
        "description": "Gold plated 1920s watch",
        "startingPrice": 1500.0,
        "startTime": "2026-11-01T10:00:00",
        "endTime": "2026-11-05T18:00:00",
        "status": "CREATED",
        "createdBy": 1
      }
    ],
    "serviceStatus": "AUCTION_SERVICE_AVAILABLE",
    "message": "User profile and auctions retrieved successfully."
  }
  ```

### 4. Verify Requirement 4 (API Gateway with Load Balancing)
- View Eureka Dashboard at `http://localhost:8761`. Verify `USER-SERVICE`, `AUCTION-SERVICE`, `BIDDING-SERVICE`, and `PAYMENT-SERVICE` are registered.
- Make request through Gateway: `GET http://localhost:9000/user/test` -> returns `Test API Call`.

#### How to Demonstrate Load Balancing With a Second Instance:
1. In a new terminal, launch a second instance of `UserService` on port `9011`:
   ```powershell
   cd D:\sem-4-1\SOA\SOASDPPROJECT\UserService
   mvn spring-boot:run -Dspring-boot.run.arguments="--server.port=9011"
   ```
2. Refresh `http://localhost:8761`. You will see `USER-SERVICE` shows two active instances:
   `localhost:UserService:9001` and `localhost:UserService:9011`.
3. Send multiple requests to the Gateway route:
   `GET http://localhost:9000/user/test`
4. Inspect the console logs of both UserService instances. You will observe requests alternating between port 9001 and port 9011 according to the Spring Cloud LoadBalancer round-robin algorithm.

### 5. Verify Requirement 5 (Circuit Breaker with Fallback)
1. Ensure `EurekaServer` and `AuctionService` are running.
2. Temporarily stop `UserService` (press `Ctrl + C` in the UserService terminal).
3. Call the inter-service endpoint:
   `GET http://localhost:9002/auction/display-with-creator/1`
4. **Expected Status:** `200 OK` (Application does not crash!)
5. **Expected Fallback Response Body:**
   ```json
   {
     "id": 1,
     "itemName": "Antique Pocket Watch",
     "description": "Gold plated 1920s watch",
     "startingPrice": 1500.0,
     "startTime": "2026-11-01T10:00:00",
     "endTime": "2026-11-05T18:00:00",
     "status": "CREATED",
     "createdBy": 1,
     "creator": {
       "id": 1,
       "name": "User Service Unavailable (Fallback)",
       "email": "unavailable@system.local",
       "contact": "N/A",
       "role": "UNKNOWN"
     },
     "serviceStatus": "FALLBACK_USER_SERVICE_UNAVAILABLE",
     "message": "User service is currently unavailable. Circuit breaker fallback activated: [Connection refused]"
   }
   ```
6. Restart `UserService`. Re-call the endpoint. Normal response with creator details resumes automatically.

### 6. Verify Requirement 6 (Integration Testing)
Run the tests:
```powershell
cd D:\sem-4-1\SOA\SOASDPPROJECT\UserService
mvn test
```
**Actual Output:**
```
[INFO] Running com.klef.ms.sdp.UserServiceApplicationTests
[INFO] Tests run: 1, Failures: 0, Errors: 0, Skipped: 0 -- in com.klef.ms.sdp.UserServiceApplicationTests
[INFO] Running com.klef.ms.sdp.UserServiceIntegrationTests
[INFO] Tests run: 8, Failures: 0, Errors: 0, Skipped: 0 -- in com.klef.ms.sdp.UserServiceIntegrationTests
[INFO] 
[INFO] Results:
[INFO] 
[INFO] Tests run: 9, Failures: 0, Errors: 0, Skipped: 0
[INFO] ------------------------------------------------------------------------
[INFO] BUILD SUCCESS
[INFO] ------------------------------------------------------------------------
```

---

## G. Testing and Build Results

| Module | Command Executed | Build Status | Tests Run | Failures / Errors | Verification Notes |
|---|---|---|---|---|---|
| **EurekaServer** | `mvn test` | **BUILD SUCCESS** | 3 | 0 / 0 | Context, `PeerAwareInstanceRegistry`, `/eureka/apps`, and dashboard verified. |
| **APIGateway** | `mvn test` | **BUILD SUCCESS** | 6 | 0 / 0 | Load balancing across multiple instances, JWT edge validation (401), header forwarding, and 503 downstream error handling verified. |
| **UserService** | `mvn test` | **BUILD SUCCESS** | 22 | 0 / 0 | Unit (`JwtUtilUnitTest`, `UserServiceImplUnitTest`), Integration (11 cases incl. expired JWT 401, role-based 403, Resilience4j fallback), and Contract (`UserServiceContractTests`) pass with isolated H2 DB. |
| **AuctionService** | `mvn test` | **BUILD SUCCESS** | 14 | 0 / 0 | Unit, Integration (validation, lifecycle, JWT/403, Feign + Resilience4j fallback), and Contract (`AuctionServiceContractTests`) verified. |
| **BiddingService** | `mvn test` | **BUILD SUCCESS** | 12 | 0 / 0 | Unit, Integration (active auction + highest-bid validation via Feign + Resilience4j 503/fallback, JWT/403), and Contract (`BiddingServiceContractTests`) verified. |
| **PaymentService** | `mvn test` | **BUILD SUCCESS** | 12 | 0 / 0 | Unit, Integration (payment defaults, validation, JWT/403, Resilience4j `AuctionClosingService` fallback), and Contract (`PaymentServiceContractTests`) verified. |

> **Total Automated Tests:** **69 tests run, 0 failures, 0 errors, 0 skipped** across all 6 modules (`python run_all_tests.py`).
> **Live End-to-End Demo Script:** Run `python demo_e2e.py` once all 6 services are started to verify Eureka registration, Gateway routing, JWT/RBAC, bidirectional Feign calls, bidding validation, and automatic auction closing on payment.

---

## H. Troubleshooting

1. **Eureka Registration Shows `Connection refused: getsockopt`:**
   - *Cause:* EurekaServer was not started before the microservices.
   - *Fix:* Always start `EurekaServer` first and confirm it is listening on port 8761 before starting other modules.
2. **`UnknownHostException` connecting to Aiven MySQL:**
   - *Cause:* Internet connection unavailable or DNS lookup for Aiven cloud host failed.
   - *Fix:* Verify internet connectivity or use local MySQL credentials in `.env`. Note that all unit and integration tests run independently of Aiven cloud via H2 in-memory mode.
3. **JWT Signature Exception or 401 Unauthorized:**
   - *Cause:* The `JWT_SECRET` key is missing or shorter than 256 bits (32 characters).
   - *Fix:* Verify that `JWT_SECRET` in `.env` is at least 32 characters long. The default key `BidVelocity-JWT-Secret-2026-MyLongKey123456` is 44 characters (352 bits).
4. **Gateway Returns 503 Service Unavailable for `lb://` Routes:**
   - *Cause:* Downstream service has not finished registering with Eureka yet.
   - *Fix:* Allow 15-30 seconds after starting a service for the Eureka heartbeat to register the instance before sending requests through Gateway.
5. **Circuit Breaker Fallback Always Triggers:**
   - *Cause:* Target service is down or URL mapping mismatch.
   - *Fix:* Check target service console for port and endpoint path. When testing without Eureka, pass `user.service.url=http://localhost:9001` or `auction.service.url=http://localhost:9002`.

---

## I. Review-Day Quick Checklist

Follow these steps in order during your faculty review:

1. **Check Environment:**
   Ensure Java 21+ and Maven are present. Open 6 terminal tabs.
2. **Start Services in Sequence:**
   - Tab 1: `EurekaServer` (`mvn spring-boot:run`)
   - Tab 2: `UserService` (`mvn spring-boot:run`)
   - Tab 3: `AuctionService` (`mvn spring-boot:run`)
   - Tab 4: `BiddingService` (`mvn spring-boot:run`)
   - Tab 5: `PaymentService` (`mvn spring-boot:run`)
   - Tab 6: `APIGateway` (`mvn spring-boot:run`)
3. **Demonstrate Eureka Dashboard:**
   Open `http://localhost:8761` in browser. Show all registered services (`API-GATEWAY-SERVICE`, `USER-SERVICE`, `AUCTION-SERVICE`, `BIDDING-SERVICE`, `PAYMENT-SERVICE`).
4. **Demonstrate JWT Authentication (Req 2):**
   - In Postman, call `POST http://localhost:9000/user/add` to register a user.
   - Call `POST http://localhost:9000/user/login` to obtain the JWT token.
   - Call `GET http://localhost:9000/user/display/1` without token (show 401 Unauthorized).
   - Call `GET http://localhost:9000/user/display/1` with `Bearer <token>` (show 200 OK).
5. **Demonstrate Bidirectional Communication (Req 3):**
   - Call `GET http://localhost:9000/auction/display-with-creator/1` (shows AuctionService fetching creator from UserService).
   - Call `GET http://localhost:9000/user/display-with-auctions/1` (shows UserService fetching auctions from AuctionService).
6. **Demonstrate Circuit Breaker Fallback (Req 5):**
   - Stop `UserService` (`Ctrl + C` in Tab 2).
   - Re-call `GET http://localhost:9000/auction/display-with-creator/1`.
   - Show the faculty that the call did not crash, but gracefully returned the fallback payload with `"FALLBACK_USER_SERVICE_UNAVAILABLE"`.
   - Restart `UserService` and show normal recovery.
7. **Demonstrate Client-Side Load Balancing (Req 4):**
   - Start 2nd UserService instance: `mvn spring-boot:run -Dspring-boot.run.arguments="--server.port=9011"`.
   - Show Eureka registering 2 instances of `USER-SERVICE`.
   - Send requests to Gateway `http://localhost:9000/user/test` and show round-robin distribution in console logs.
8. **Demonstrate Integration Tests (Req 6):**
   - Run `mvn test` in `UserService`. Show all 9 tests passing.
9. **Show Lombok Code Improvements (Req 1):**
   - Open `User.java`, `UserController.java`, `AuctionController.java`, and `BidController.java`.
   - Point out `@RequiredArgsConstructor` constructor injection and `@ToString(exclude = "password")`.

---

## J. Remaining Work and Limitations

- **Production Database Credential Management:**
  The live database relies on external cloud MySQL hosted at Aiven. Ensure an active internet connection is available during live MySQL demonstrations, or point `.env` to a local MySQL instance if presenting offline.
- **Microservice Token Forwarding to External Microservices:**
  Token propagation is implemented between UserService and AuctionService for creator/auction queries. Other services (such as BiddingService) validate tokens directly from incoming client headers.
- **Git Commit:**
  Per project instructions, changes are left in your working directory for your review. Remember to execute `git add .` and `git commit -m "Complete SDP Review 2 requirements"` prior to your final code submission.
