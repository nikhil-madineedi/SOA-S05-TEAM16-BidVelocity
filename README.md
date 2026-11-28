# BidVelocity — Microservices Online Auction Platform

BidVelocity is a distributed online auction and bidding platform built with **Spring Boot 3**, **Spring Cloud (Eureka, API Gateway, OpenFeign)**, **Resilience4j**, **JWT Authentication**, and **Aiven Cloud MySQL**.

---

## Architecture Overview

```
                      +-----------------------------+
                      |       Client / Browser      |
                      +-----------------------------+
                                     |
                                     v
                      +-----------------------------+
                      |      API Gateway (:9000)    |
                      +-----------------------------+
                                     |
         +---------------------------+---------------------------+
         |                           |                           |
         v                           v                           v
+------------------+        +------------------+        +------------------+
|   User Service   |        |  Auction Service |        | Bidding Service  |
|      (:9001)     |        |      (:9002)     |        |      (:9003)     |
+------------------+        +------------------+        +------------------+
         |                           |                           |
         +---------------------------+---------------------------+
                                     |
                                     v
                            +------------------+
                            |  Payment Service |
                            |      (:9004)     |
                            +------------------+
                                     |
                                     v
                            +------------------+
                            |  Eureka Server   |
                            |      (:8761)     |
                            +------------------+
```

---

## Services & Ports

| Service | Port | Description | Root Actuator Info | Swagger UI |
|---|---|---|---|---|
| **Eureka Server** | `8761` | Service Registry & Discovery | `http://localhost:8761/` | N/A |
| **API Gateway** | `9000` | Unified Routing & JWT Token Filtering | `http://localhost:9000/` | N/A |
| **User Service** | `9001` | User registration, login, JWT issuance | `http://localhost:9001/` | `http://localhost:9001/swagger-ui/index.html` |
| **Auction Service** | `9002` | Auction listing, lifecycle, item management | `http://localhost:9002/` | `http://localhost:9002/swagger-ui/index.html` |
| **Bidding Service** | `9003` | Real-time bidding, validation, Feign client | `http://localhost:9003/` | `http://localhost:9003/swagger-ui/index.html` |
| **Payment Service** | `9004` | Wallet & 25% Refundable Auction Entry Pass | `http://localhost:9004/` | `http://localhost:9004/swagger-ui/index.html` |

---

## Review 3 Special Feature: Wallet & 25% Refundable Auction Entry Pass

To eliminate fake bidding and protect auction integrity, BidVelocity implements an automated entry pass model:

1. **User Wallet (`/wallet/deposit`)**: Bidders maintain a balance inside the system.
2. **25% Entry Pass (`/wallet/enter`)**: Upon placing their first bid on an auction, **25% of the auction starting price** is locked from the user's wallet as a security deposit.
3. **Unlimited Bidding**: Once the entry pass is active for that auction, the bidder can place unlimited higher bids without additional deposits.
4. **Automated Settlement & Full Refunds**:
   - When the auction closes and the winning bidder completes payment (`/payment/pay`), their 25% pass deposit is applied directly toward their purchase total.
   - All unsuccessful participants automatically receive **100% of their 25% deposit refunded** back to their wallet.

---

## Docker Hub Images

All microservices are pre-built and publicly available on Docker Hub:

- `docker.io/nikhilmadineedi/eureka-server:latest`
- `docker.io/nikhilmadineedi/api-gateway:latest`
- `docker.io/nikhilmadineedi/user-service:latest`
- `docker.io/nikhilmadineedi/auction-service:latest`
- `docker.io/nikhilmadineedi/bidding-service:latest`
- `docker.io/nikhilmadineedi/payment-service:latest`

---

## Local Deployment with Docker Desktop

```bash
docker compose pull
docker compose up -d
```

Verify running containers:
```bash
docker compose ps
```

---

## AWS Free Tier Deployment Guide (No Terraform Required)

### 1. Launch EC2 Instance in AWS Console
1. Navigate to **EC2 Console** > **Launch Instance**.
2. **Name**: `BidVelocity-Server`
3. **OS**: `Ubuntu Server 24.04 LTS` (64-bit x86).
4. **Instance Type**: `t2.micro` (or `t3.micro` — 100% Free Tier Eligible).
5. **Key Pair**: Select or create a key pair (or proceed without a key pair to use browser-based **EC2 Instance Connect**).
6. **Storage**: Change 8 GiB to **20 GiB or 30 GiB gp3** (AWS Free Tier includes up to 30 GiB EBS free).

### 2. Configure Security Group (Inbound Rules)
Add Inbound Rules for all platform ports:
- **SSH** (`22`) -> `0.0.0.0/0`
- **Custom TCP** (`8761`) -> `0.0.0.0/0` (Eureka Dashboard)
- **Custom TCP** (`9000`) -> `0.0.0.0/0` (API Gateway)
- **Custom TCP** (`9001`) -> `0.0.0.0/0` (User Service)
- **Custom TCP** (`9002`) -> `0.0.0.0/0` (Auction Service)
- **Custom TCP** (`9003`) -> `0.0.0.0/0` (Bidding Service)
- **Custom TCP** (`9004`) -> `0.0.0.0/0` (Payment Service)

### 3. Connect to EC2
In the EC2 Console, select `BidVelocity-Server`, click **Connect**, and choose **EC2 Instance Connect** (1-click browser terminal).

### 4. Run Setup Commands
Run the following commands inside the EC2 terminal:

```bash
# Step A: Enable 4GB swap space (allows 6 microservices to run smoothly on 1GB RAM)
sudo fallocate -l 4G /swapfile
sudo chmod 600 /swapfile
sudo mkswap /swapfile
sudo swapon /swapfile
echo '/swapfile none swap sw 0 0' | sudo tee -a /etc/fstab

# Step B: Install Docker & Docker Compose
sudo apt update && sudo apt install -y docker.io docker-compose-v2 git
sudo systemctl enable --now docker
sudo usermod -aG docker ubuntu

# Step C: Clone repository and launch containers
git clone https://github.com/nikhil-madineedi/SOA-S05-TEAM16-BidVelocity.git
cd SOA-S05-TEAM16-BidVelocity
sudo docker compose pull
sudo docker compose up -d
```

### 5. Access Endpoints Live
Replace `<EC2_PUBLIC_IP>` with your instance's Public IPv4 address:

- **Eureka Service Registry**: `http://<EC2_PUBLIC_IP>:8761/`
- **API Gateway Health**: `http://<EC2_PUBLIC_IP>:9000/actuator/health`
- **User Service Swagger**: `http://<EC2_PUBLIC_IP>:9001/swagger-ui/index.html`
- **Auction Service Swagger**: `http://<EC2_PUBLIC_IP>:9002/swagger-ui/index.html`
- **Bidding Service Swagger**: `http://<EC2_PUBLIC_IP>:9003/swagger-ui/index.html`
- **Payment Service Swagger**: `http://<EC2_PUBLIC_IP>:9004/swagger-ui/index.html`
