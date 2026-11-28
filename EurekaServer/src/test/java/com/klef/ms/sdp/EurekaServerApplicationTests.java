package com.klef.ms.sdp;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;

import com.netflix.eureka.registry.PeerAwareInstanceRegistry;

@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
class EurekaServerApplicationTests {

	@LocalServerPort
	private int port;

	@Autowired
	private PeerAwareInstanceRegistry instanceRegistry;

	private final HttpClient httpClient = HttpClient.newHttpClient();

	@Test
	@DisplayName("Eureka registry initializes and exposes /eureka/apps and dashboard")
	void eurekaServerAndRegistryAvailable() throws Exception {
		assertThat(instanceRegistry).isNotNull();

		HttpRequest appsReq = HttpRequest.newBuilder()
				.uri(URI.create("http://localhost:" + port + "/eureka/apps"))
				.header("Accept", "application/json")
				.GET()
				.build();
		HttpResponse<String> appsRes = httpClient.send(appsReq, HttpResponse.BodyHandlers.ofString());
		assertThat(appsRes.statusCode()).isEqualTo(200);
		assertThat(appsRes.body()).contains("applications");

		HttpRequest dashboardReq = HttpRequest.newBuilder()
				.uri(URI.create("http://localhost:" + port + "/"))
				.GET()
				.build();
		HttpResponse<String> dashboardRes = httpClient.send(dashboardReq, HttpResponse.BodyHandlers.ofString());
		assertThat(dashboardRes.statusCode()).isEqualTo(200);
	}
}
