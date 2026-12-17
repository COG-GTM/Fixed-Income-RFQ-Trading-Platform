package com.javieraviles.splitthemonolith;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.javieraviles.splitthemonolith.support.ConfirmationServiceStub;
import com.javieraviles.splitthemonolith.support.ConfirmationServiceStub.RecordedRequest;

// E2E over real HTTP with use.confirmation.service=true: RFQ saga commit/rollback, credit top-up -> ConfirmationMS, RFQ read/delete (README "REST Endpoints").
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
		"use.confirmation.service=true", "spring.datasource.generate-unique-name=true", "server.address=127.0.0.1" })
class RfqTradeLifecycleEndToEndTest {

	private static final ConfirmationServiceStub CONFIRMATION_MS = new ConfirmationServiceStub();
	private static final ObjectMapper MAPPER = new ObjectMapper();

	@DynamicPropertySource
	static void confirmationServiceUrl(final DynamicPropertyRegistry registry) {
		registry.add("confirmationms.url", () -> CONFIRMATION_MS.baseUrl);
	}

	@AfterAll
	static void stopStub() {
		CONFIRMATION_MS.close();
	}

	@Autowired
	private TestRestTemplate http;

	private JsonNode json(final ResponseEntity<String> response, final HttpStatus expected) throws Exception {
		assertThat(response.getStatusCode()).isEqualTo(expected);
		return MAPPER.readTree(response.getBody());
	}

	private Map<String, Object> rfq(final long counterpartyId, final long bondId, final String notional,
			final String price) {
		return Map.of("counterpartyId", counterpartyId, "bondId", bondId, "notionalAmount", notional,
				"executionPrice", price, "side", "BUY");
	}

	@Test
	void counterpartyTradesBondTopsUpCreditAndTradesAgain() throws Exception {
		final long cpId = json(http.postForEntity("/counterparties", Map.of("name", "Woodgrove Asset Management",
				"lei", "549300WOODGROVE0001", "creditLimit", "10000000.00"), String.class), HttpStatus.CREATED)
						.get("id").asLong();
		final long bondId = json(http.postForEntity("/bonds", Map.of("isin", "US91282E2E01", "issuer", "US Treasury",
				"couponRate", "4.2500", "maturityDate", "2035-05-15", "availableNotional", "20000000.00"),
				String.class), HttpStatus.CREATED).get("id").asLong();

		final JsonNode firstRfq = json(http.postForEntity("/rfqs", rfq(cpId, bondId, "4000000.00", "3990000.00"),
				String.class), HttpStatus.CREATED);
		assertThat(firstRfq.get("status").asText()).isEqualTo("EXECUTED");
		assertThat(firstRfq.get("createdAt").isNull()).isFalse();
		final long firstRfqId = firstRfq.get("id").asLong();
		assertThat(json(http.getForEntity("/bonds/" + bondId, String.class), HttpStatus.OK)
				.get("availableNotional").decimalValue()).isEqualByComparingTo("16000000.00");
		assertThat(json(http.getForEntity("/counterparties/" + cpId, String.class), HttpStatus.OK)
				.get("availableCredit").decimalValue()).isEqualByComparingTo("6010000.00");

		final ResponseEntity<String> rejected = http.postForEntity("/rfqs",
				rfq(cpId, bondId, "7000000.00", "6980000.00"), String.class);
		assertThat(rejected.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
		assertThat(json(http.getForEntity("/bonds/" + bondId, String.class), HttpStatus.OK)
				.get("availableNotional").decimalValue()).isEqualByComparingTo("16000000.00");

		CONFIRMATION_MS.reset(201);
		final JsonNode toppedUp = json(http.exchange("/counterparties/" + cpId, HttpMethod.PATCH,
				new HttpEntity<>(Map.of("amount", "1000000.00", "operation", "ADD")), String.class), HttpStatus.OK);
		assertThat(toppedUp.get("availableCredit").decimalValue()).isEqualByComparingTo("7010000.00");
		assertThat(CONFIRMATION_MS.requests).hasSize(1);
		final RecordedRequest confirmation = CONFIRMATION_MS.requests.get(0);
		assertThat(confirmation.path).isEqualTo("/confirmations/");
		final JsonNode confirmationBody = MAPPER.readTree(confirmation.body);
		assertThat(confirmationBody.get("counterpartyName").asText()).isEqualTo("Woodgrove Asset Management");
		assertThat(confirmationBody.get("creditAmount").decimalValue()).isEqualByComparingTo("1000000.00");

		final long secondRfqId = json(http.postForEntity("/rfqs", rfq(cpId, bondId, "7000000.00", "6980000.00"),
				String.class), HttpStatus.CREATED).get("id").asLong();
		assertThat(json(http.getForEntity("/bonds/" + bondId, String.class), HttpStatus.OK)
				.get("availableNotional").decimalValue()).isEqualByComparingTo("9000000.00");
		assertThat(json(http.getForEntity("/counterparties/" + cpId, String.class), HttpStatus.OK)
				.get("availableCredit").decimalValue()).isEqualByComparingTo("30000.00");

		final JsonNode secondRfq = json(http.getForEntity("/rfqs/" + secondRfqId, String.class), HttpStatus.OK);
		assertThat(secondRfq.get("counterpartyId").asLong()).isEqualTo(cpId);
		assertThat(secondRfq.get("bondId").asLong()).isEqualTo(bondId);
		assertThat(secondRfq.get("notionalAmount").decimalValue()).isEqualByComparingTo("7000000.00");
		assertThat(json(http.getForEntity("/rfqs", String.class), HttpStatus.OK).findValuesAsText("id"))
				.contains(String.valueOf(firstRfqId), String.valueOf(secondRfqId));

		http.delete("/rfqs/" + firstRfqId);
		assertThat(http.getForEntity("/rfqs/" + firstRfqId, String.class).getStatusCode())
				.isEqualTo(HttpStatus.NOT_FOUND);
	}
}
