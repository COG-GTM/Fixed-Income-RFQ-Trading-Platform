package com.javieraviles.splitthemonolith;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

// Covers the README trading flow end to end over real HTTP: create counterparty and bond, update them, execute an RFQ, reject an oversized RFQ atomically, then delete everything.
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT, properties = { "spring.datasource.generate-unique-name=true",
		"use.confirmation.service=false", "server.address=127.0.0.1" })
class RfqTradingEndToEndTest {

	private static final ObjectMapper MAPPER = new ObjectMapper();

	@Autowired
	private TestRestTemplate http;

	private ResponseEntity<String> send(final HttpMethod method, final String path, final String json) {
		final HttpHeaders headers = new HttpHeaders();
		headers.setContentType(MediaType.APPLICATION_JSON);
		return http.exchange(path, method, new HttpEntity<>(json, headers), String.class);
	}

	private JsonNode getJson(final String path) throws Exception {
		final ResponseEntity<String> response = http.getForEntity(path, String.class);
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		return MAPPER.readTree(response.getBody());
	}

	@Test
	void counterpartyAndBondLifecycleWithRfqExecution() throws Exception {
		final ResponseEntity<String> cpCreated = send(HttpMethod.POST, "/counterparties",
				"{\"name\":\"Pinecrest Asset Management\",\"lei\":\"5493000PINECREST0001\",\"creditLimit\":10000000.00}");
		assertThat(cpCreated.getStatusCode()).isEqualTo(HttpStatus.CREATED);
		final long cpId = MAPPER.readTree(cpCreated.getBody()).get("id").asLong();

		final ResponseEntity<String> bondCreated = send(HttpMethod.POST, "/bonds",
				"{\"isin\":\"US91282CJL54\",\"issuer\":\"US Treasury\",\"couponRate\":4.5000,"
						+ "\"maturityDate\":\"2033-11-15\",\"availableNotional\":3000000.00}");
		assertThat(bondCreated.getStatusCode()).isEqualTo(HttpStatus.CREATED);
		final long bondId = MAPPER.readTree(bondCreated.getBody()).get("id").asLong();

		assertThat(send(HttpMethod.PUT, "/bonds/" + bondId,
				"{\"isin\":\"US91282CJL54\",\"issuer\":\"United States Treasury\",\"couponRate\":4.5000,"
						+ "\"maturityDate\":\"2033-11-15\",\"availableNotional\":3000000.00}").getStatusCode())
				.isEqualTo(HttpStatus.OK);
		assertThat(getJson("/bonds/" + bondId).get("issuer").asText()).isEqualTo("United States Treasury");

		assertThat(send(HttpMethod.PATCH, "/bonds/" + bondId, "{\"amount\":\"2000000.00\",\"operation\":\"ADD\"}")
				.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(send(HttpMethod.PATCH, "/counterparties/" + cpId,
				"{\"amount\":\"1000000.00\",\"operation\":\"ADD\"}").getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(getJson("/bonds/" + bondId).get("availableNotional").decimalValue()).isEqualByComparingTo("5000000");
		assertThat(getJson("/counterparties/" + cpId).get("availableCredit").decimalValue())
				.isEqualByComparingTo("11000000");

		final ResponseEntity<String> executed = send(HttpMethod.POST, "/rfqs", "{\"counterpartyId\":" + cpId
				+ ",\"bondId\":" + bondId + ",\"notionalAmount\":4000000.00,\"side\":\"BUY\",\"executionPrice\":3990000.00}");
		assertThat(executed.getStatusCode()).isEqualTo(HttpStatus.CREATED);
		final JsonNode rfq = MAPPER.readTree(executed.getBody());
		assertThat(rfq.get("status").asText()).isEqualTo("EXECUTED");
		final long rfqId = rfq.get("id").asLong();

		final JsonNode fetched = getJson("/rfqs/" + rfqId);
		assertThat(fetched.get("counterpartyId").asLong()).isEqualTo(cpId);
		assertThat(fetched.get("bondId").asLong()).isEqualTo(bondId);
		assertThat(fetched.get("createdAt").isNull()).isFalse();
		assertThat(getJson("/bonds/" + bondId).get("availableNotional").decimalValue()).isEqualByComparingTo("1000000");
		assertThat(getJson("/counterparties/" + cpId).get("availableCredit").decimalValue())
				.isEqualByComparingTo("7010000");

		final int rfqCountBeforeRejection = getJson("/rfqs").size();
		final ResponseEntity<String> rejected = send(HttpMethod.POST, "/rfqs", "{\"counterpartyId\":" + cpId
				+ ",\"bondId\":" + bondId + ",\"notionalAmount\":2000000.00,\"side\":\"BUY\",\"executionPrice\":1995000.00}");
		assertThat(rejected.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
		assertThat(rejected.getBody()).contains("Insufficient notional");
		assertThat(getJson("/bonds/" + bondId).get("availableNotional").decimalValue()).isEqualByComparingTo("1000000");
		assertThat(getJson("/counterparties/" + cpId).get("availableCredit").decimalValue())
				.isEqualByComparingTo("7010000");
		assertThat(getJson("/rfqs").size()).isEqualTo(rfqCountBeforeRejection);

		assertThat(send(HttpMethod.DELETE, "/rfqs/" + rfqId, null).getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(http.getForEntity("/rfqs/" + rfqId, String.class).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
		assertThat(send(HttpMethod.DELETE, "/bonds/" + bondId, null).getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(send(HttpMethod.DELETE, "/counterparties/" + cpId, null).getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(http.getForEntity("/bonds/" + bondId, String.class).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
		assertThat(http.getForEntity("/counterparties/" + cpId, String.class).getStatusCode())
				.isEqualTo(HttpStatus.NOT_FOUND);
	}
}
