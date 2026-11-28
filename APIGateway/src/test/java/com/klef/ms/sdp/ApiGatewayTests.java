package com.klef.ms.sdp;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.cloud.client.loadbalancer.LoadBalancerClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import com.sun.net.httpserver.HttpServer;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;

@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
class ApiGatewayTests {

    private static HttpServer userServer1;
    private static HttpServer userServer2;
    private static final AtomicInteger server1Hits = new AtomicInteger();
    private static final AtomicInteger server2Hits = new AtomicInteger();
    private static final AtomicReference<String> lastForwardedAuth = new AtomicReference<>();
    private static int unavailablePort;

    @LocalServerPort
    private int gatewayPort;

    @Autowired
    private LoadBalancerClient loadBalancerClient;

    @Value("${jwt.secret}")
    private String jwtSecret;

    private final HttpClient httpClient = HttpClient.newHttpClient();

    @DynamicPropertySource
    static void registerDynamicInstances(DynamicPropertyRegistry registry) throws IOException {
        userServer1 = startStubServer("instance-1", server1Hits);
        userServer2 = startStubServer("instance-2", server2Hits);

        try (ServerSocket socket = new ServerSocket(0)) {
            unavailablePort = socket.getLocalPort();
        }

        registry.add("spring.cloud.discovery.client.simple.instances.user-service[0].uri",
                () -> "http://localhost:" + userServer1.getAddress().getPort());
        registry.add("spring.cloud.discovery.client.simple.instances.user-service[1].uri",
                () -> "http://localhost:" + userServer2.getAddress().getPort());
        registry.add("spring.cloud.discovery.client.simple.instances.bidding-service[0].uri",
                () -> "http://localhost:" + unavailablePort);
    }

    private static HttpServer startStubServer(String instanceName, AtomicInteger counter) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/user/", exchange -> {
            counter.incrementAndGet();
            String auth = exchange.getRequestHeaders().getFirst("Authorization");
            if (auth != null) {
                lastForwardedAuth.set(auth);
            }
            String body = "{\"instance\":\"" + instanceName + "\",\"path\":\"" + exchange.getRequestURI().getPath() + "\"}";
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        });
        server.start();
        return server;
    }

    @AfterAll
    static void stopServers() {
        if (userServer1 != null) {
            userServer1.stop(0);
        }
        if (userServer2 != null) {
            userServer2.stop(0);
        }
    }

    private String generateToken(long offsetMs) {
        long now = System.currentTimeMillis();
        return Jwts.builder()
                .setSubject("gateway-user@example.com")
                .claim("userId", 1L)
                .claim("role", "ROLE_CUSTOMER")
                .setIssuedAt(new Date(now))
                .setExpiration(new Date(now + offsetMs))
                .signWith(Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8)), SignatureAlgorithm.HS256)
                .compact();
    }

    @Test
    @DisplayName("Gateway: Load balancing, JWT validation (401/forward), and 503 downstream error handling")
    void gatewayLoadBalancingJwtAndErrorHandling() throws Exception {
        assertThat(loadBalancerClient).isNotNull();

        server1Hits.set(0);
        server2Hits.set(0);
        for (int i = 0; i < 6; i++) {
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create("http://localhost:" + gatewayPort + "/user/test"))
                    .GET()
                    .build();
            HttpResponse<String> res = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
            assertThat(res.statusCode()).isEqualTo(200);
        }
        assertThat(server1Hits.get()).isGreaterThan(0);
        assertThat(server2Hits.get()).isGreaterThan(0);

        HttpResponse<String> missingRes = httpClient.send(
                HttpRequest.newBuilder().uri(URI.create("http://localhost:" + gatewayPort + "/user/displayall")).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(missingRes.statusCode()).isEqualTo(401);
        assertThat(missingRes.body()).contains("API-Gateway");

        String expired = generateToken(-60_000L);
        HttpResponse<String> expiredRes = httpClient.send(
                HttpRequest.newBuilder()
                        .uri(URI.create("http://localhost:" + gatewayPort + "/user/displayall"))
                        .header("Authorization", "Bearer " + expired)
                        .GET()
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(expiredRes.statusCode()).isEqualTo(401);
        assertThat(expiredRes.body()).contains("JWT token has expired");

        String validToken = generateToken(300_000L);
        lastForwardedAuth.set(null);
        HttpResponse<String> validRes = httpClient.send(
                HttpRequest.newBuilder()
                        .uri(URI.create("http://localhost:" + gatewayPort + "/user/display/1"))
                        .header("Authorization", "Bearer " + validToken)
                        .GET()
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(validRes.statusCode()).isEqualTo(200);
        assertThat(lastForwardedAuth.get()).isEqualTo("Bearer " + validToken);

        HttpResponse<String> downRes = httpClient.send(
                HttpRequest.newBuilder()
                        .uri(URI.create("http://localhost:" + gatewayPort + "/bid/display/1"))
                        .header("Authorization", "Bearer " + validToken)
                        .GET()
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(downRes.statusCode()).isEqualTo(503);
        assertThat(downRes.body()).contains("Service Unavailable").contains("API-Gateway");
    }
}
