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
	@DisplayName("Eureka Server context and registry bean initialize cleanly")
	void contextLoads() {
		assertThat(instanceRegistry).isNotNull();
	}

	@Test
	@DisplayName("Eureka registry endpoint /eureka/apps responds with 200 OK")
	void eurekaAppsEndpointAvailable() throws Exception {
		HttpRequest request = HttpRequest.newBuilder()
				.uri(URI.create("http://localhost:" + port + "/eureka/apps"))
				.header("Accept", "application/json")
				.GET()
				.build();

		HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());

		assertThat(response.statusCode()).isEqualTo(200);
		assertThat(response.body()).contains("applications");
	}

	@Test
	@DisplayName("Eureka Dashboard endpoint / responds with 200 OK")
	void eurekaDashboardAvailable() throws Exception {
		HttpRequest request = HttpRequest.newBuilder()
				.uri(URI.create("http://localhost:" + port + "/"))
				.GET()
				.build();

		HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());

		assertThat(response.statusCode()).isEqualTo(200);
	}

}
