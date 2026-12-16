package com.javieraviles.splitthemonolith.restclient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.client.HttpServerErrorException;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.javieraviles.splitthemonolith.dto.TradeConfirmationDto;
import com.javieraviles.splitthemonolith.support.ConfirmationServiceStub;
import com.javieraviles.splitthemonolith.support.ConfirmationServiceStub.RecordedRequest;

// Covers TradeConfirmationMicroserviceClient over real HTTP (README: ConfirmationMS; application.properties confirmationms.url).
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE,
		properties = "spring.datasource.generate-unique-name=true")
class TradeConfirmationMicroserviceClientTest {

	private static final ConfirmationServiceStub CONFIRMATION_MS = new ConfirmationServiceStub();

	@DynamicPropertySource
	static void confirmationServiceUrl(final DynamicPropertyRegistry registry) {
		registry.add("confirmationms.url", () -> CONFIRMATION_MS.baseUrl);
	}

	@AfterAll
	static void stopStub() {
		CONFIRMATION_MS.close();
	}

	@Autowired
	private TradeConfirmationMicroserviceClient client;

	@BeforeEach
	void resetStub() {
		CONFIRMATION_MS.reset(201);
	}

	@Test
	void sendConfirmation_postsJsonConfirmationToConfirmationsEndpoint() throws Exception {
		client.sendConfirmation(new TradeConfirmationDto("Contoso Insurance", new BigDecimal("125000.50")));

		assertThat(CONFIRMATION_MS.requests).hasSize(1);
		final RecordedRequest request = CONFIRMATION_MS.requests.get(0);
		assertThat(request.method).isEqualTo("POST");
		assertThat(request.path).isEqualTo("/confirmations/");
		assertThat(request.contentType).startsWith("application/json");
		final JsonNode body = new ObjectMapper().readTree(request.body);
		assertThat(body.get("counterpartyName").asText()).isEqualTo("Contoso Insurance");
		assertThat(body.get("creditAmount").decimalValue()).isEqualByComparingTo("125000.50");
	}

	@Test
	void sendConfirmation_whenConfirmationServiceFails_propagatesServerError() {
		CONFIRMATION_MS.reset(503);

		assertThatThrownBy(
				() -> client.sendConfirmation(new TradeConfirmationDto("Contoso Insurance", BigDecimal.TEN)))
						.isInstanceOf(HttpServerErrorException.class)
						.hasMessageContaining("503");
		assertThat(CONFIRMATION_MS.requests).hasSize(1);
	}
}
