"""
BidVelocity End-to-End Verification & Demonstration Script
Tests the complete running microservices stack through API Gateway (http://localhost:9000).
Uses Python standard library only (no external dependencies).
"""

import json
import sys
import time
import urllib.error
import urllib.request

EUREKA_URL = "http://localhost:8761/eureka/apps"
GATEWAY_URL = "http://localhost:9000"


def request(method, url, body=None, token=None, headers=None):
    hdrs = {"Accept": "application/json"}
    if headers:
        hdrs.update(headers)
    data = None
    if body is not None:
        data = json.dumps(body).encode("utf-8")
        hdrs["Content-Type"] = "application/json"
    if token:
        hdrs["Authorization"] = f"Bearer {token}"

    req = urllib.request.Request(url, data=data, headers=hdrs, method=method)
    try:
        with urllib.request.urlopen(req, timeout=10) as resp:
            raw = resp.read().decode("utf-8")
            try:
                return resp.status, json.loads(raw)
            except json.JSONDecodeError:
                return resp.status, raw
    except urllib.error.HTTPError as err:
        raw = err.read().decode("utf-8")
        try:
            return err.code, json.loads(raw)
        except json.JSONDecodeError:
            return err.code, raw


def assert_status(name, actual, expected, payload=None):
    if actual != expected:
        print(f"[FAIL] {name}: expected HTTP {expected}, got {actual} -> {payload}")
        sys.exit(1)
    print(f"[PASS] {name} (HTTP {actual})")


def main():
    suffix = str(int(time.time()))[-6:]
    cust_email = f"customer.{suffix}@bidvelocity.com"
    admin_email = f"admin.{suffix}@bidvelocity.com"
    cust_contact = f"98{suffix}12"[:10]
    admin_contact = f"99{suffix}34"[:10]

    print("=== 1. EUREKA SERVICE DISCOVERY CHECK ===")
    status, apps = request("GET", EUREKA_URL)
    assert_status("Eureka Registry /eureka/apps", status, 200, apps)
    registered = [app["name"] for app in apps.get("applications", {}).get("application", [])]
    print("Registered services:", registered)

    print("\n=== 2. API GATEWAY HEALTH CHECK ===")
    status, health = request("GET", f"{GATEWAY_URL}/actuator/health")
    assert_status("Gateway /actuator/health", status, 200, health)

    print("\n=== 3. USER REGISTRATION & VALIDATION (UserService via Gateway) ===")
    status, cust = request("POST", f"{GATEWAY_URL}/user/add", {
        "name": "Demo Customer",
        "email": cust_email,
        "password": "Password123!",
        "contact": cust_contact,
        "role": "CUSTOMER",
    })
    assert_status("Register CUSTOMER", status, 201, cust)
    cust_id = cust["id"]

    status, dup = request("POST", f"{GATEWAY_URL}/user/add", {
        "name": "Demo Customer",
        "email": cust_email,
        "password": "Password123!",
        "contact": "9777777777",
        "role": "CUSTOMER",
    })
    assert_status("Duplicate email rejected", status, 400, dup)

    status, admin = request("POST", f"{GATEWAY_URL}/user/add", {
        "name": "Demo Admin",
        "email": admin_email,
        "password": "AdminPass123!",
        "contact": admin_contact,
        "role": "ADMIN",
    })
    assert_status("Register ADMIN", status, 201, admin)

    print("\n=== 4. JWT AUTHENTICATION & ROLE-BASED SECURITY ===")
    status, cust_login = request("POST", f"{GATEWAY_URL}/user/login", {
        "email": cust_email,
        "password": "Password123!",
    })
    assert_status("CUSTOMER Login", status, 200, cust_login)
    cust_token = cust_login["token"]

    status, admin_login = request("POST", f"{GATEWAY_URL}/user/login", {
        "email": admin_email,
        "password": "AdminPass123!",
    })
    assert_status("ADMIN Login", status, 200, admin_login)
    admin_token = admin_login["token"]

    status, unauth = request("GET", f"{GATEWAY_URL}/user/displayall")
    assert_status("Gateway rejects missing JWT", status, 401, unauth)

    status, forbidden = request("GET", f"{GATEWAY_URL}/user/displayall", token=cust_token)
    assert_status("CUSTOMER forbidden on ADMIN endpoint", status, 403, forbidden)

    status, all_users = request("GET", f"{GATEWAY_URL}/user/displayall", token=admin_token)
    assert_status("ADMIN accesses /user/displayall", status, 200)

    print("\n=== 5. AUCTION LIFECYCLE & BIDIRECTIONAL INTER-SERVICE CALLS ===")
    status, auction = request("POST", f"{GATEWAY_URL}/auction/add", {
        "itemName": f"Omega Seamaster {suffix}",
        "description": "Automatic chronometer",
        "startingPrice": 1500.0,
        "startTime": "2026-11-28T10:00:00",
        "endTime": "2026-12-30T18:00:00",
        "createdBy": cust_id,
    }, token=cust_token)
    assert_status("Create Auction", status, 201, auction)
    auction_id = auction["id"]

    status, started = request("PUT", f"{GATEWAY_URL}/auction/start/{auction_id}", token=cust_token)
    assert_status("Start Auction (ACTIVE)", status, 200, started)

    status, with_creator = request("GET", f"{GATEWAY_URL}/auction/display-with-creator/{auction_id}", token=cust_token)
    assert_status("AuctionService -> UserService Feign", status, 200, with_creator)
    assert with_creator["serviceStatus"] == "USER_SERVICE_AVAILABLE"

    status, with_auctions = request("GET", f"{GATEWAY_URL}/user/display-with-auctions/{cust_id}", token=cust_token)
    assert_status("UserService -> AuctionService Feign", status, 200, with_auctions)
    assert with_auctions["serviceStatus"] == "AUCTION_SERVICE_AVAILABLE"

    print("\n=== 6. BIDDING VALIDATION & HIGHEST BID ===")
    status, bid1 = request("POST", f"{GATEWAY_URL}/bid/add", {
        "auctionId": auction_id,
        "bidAmount": 1800.0,
    }, token=cust_token)
    assert_status("Place valid bid (1800.0)", status, 201, bid1)

    status, low_bid = request("POST", f"{GATEWAY_URL}/bid/add", {
        "auctionId": auction_id,
        "bidAmount": 1700.0,
    }, token=cust_token)
    assert_status("Reject lower bid (1700.0)", status, 400, low_bid)

    status, highest = request("GET", f"{GATEWAY_URL}/bid/highest/{auction_id}", token=cust_token)
    assert_status("Fetch highest bid", status, 200, highest)

    status, auction_bids = request("GET", f"{GATEWAY_URL}/bid/auction-with-bids/{auction_id}", token=cust_token)
    assert_status("BiddingService -> AuctionService Feign", status, 200, auction_bids)

    print("\n=== 7. PAYMENT & AUTOMATIC AUCTION CLOSING ===")
    status, payment = request("POST", f"{GATEWAY_URL}/payments", {
        "auctionId": auction_id,
        "winnerId": cust_id,
        "amount": 1800.00,
        "paymentMethod": "UPI",
    }, token=cust_token)
    assert_status("Create Payment", status, 201, payment)

    status, closed_auction = request("GET", f"{GATEWAY_URL}/auction/display/{auction_id}", token=cust_token)
    assert_status("Verify Auction automatically CLOSED after payment", status, 200, closed_auction)
    if closed_auction["status"] != "CLOSED":
        print(f"[FAIL] Expected auction status CLOSED, got {closed_auction['status']}")
        sys.exit(1)

    print("\nALL END-TO-END FLOWS PASSED SUCCESSFULLY!")


if __name__ == "__main__":
    main()
