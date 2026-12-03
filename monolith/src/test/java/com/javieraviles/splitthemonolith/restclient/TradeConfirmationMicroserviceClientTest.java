package com.javieraviles.splitthemonolith.restclient;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.math.BigDecimal;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.RestTemplate;

import com.javieraviles.splitthemonolith.dto.TradeConfirmationDto;

class TradeConfirmationMicroserviceClientTest {

	private TradeConfirmationMicroserviceClient client;
	private MockRestServiceServer server;

	@BeforeEach
	void setUp() {
		final RestTemplate restTemplate = new RestTemplate();
		server = MockRestServiceServer.bindTo(restTemplate).build();
		client = new TradeConfirmationMicroserviceClient();
		ReflectionTestUtils.setField(client, "restTemplate", restTemplate);
		ReflectionTestUtils.setField(client, "confirmationMsBaseUri", "http://confirmations.test/");
	}

	@Test
	void sendConfirmationPostsJsonToConfirmationsEndpoint() {
		server.expect(requestTo("http://confirmations.test/confirmations/"))
				.andExpect(method(HttpMethod.POST))
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
				.andExpect(jsonPath("$.counterpartyName").value("Acme Asset Management"))
				.andExpect(jsonPath("$.creditAmount", Matchers.closeTo(500.0, 0.0001)))
				.andRespond(withSuccess());

		client.sendConfirmation(new TradeConfirmationDto("Acme Asset Management", new BigDecimal("500.00")));

		server.verify();
	}

	@Test
	void sendConfirmationPropagatesServerErrors() {
		server.expect(requestTo("http://confirmations.test/confirmations/")).andRespond(withServerError());

		assertThrows(HttpServerErrorException.class, () -> client
				.sendConfirmation(new TradeConfirmationDto("Acme Asset Management", new BigDecimal("1.00"))));
		server.verify();
	}
}
