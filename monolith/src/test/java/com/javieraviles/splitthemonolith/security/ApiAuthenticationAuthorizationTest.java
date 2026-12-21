package com.javieraviles.splitthemonolith.security;

import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.javieraviles.splitthemonolith.entity.Counterparty;
import com.javieraviles.splitthemonolith.entity.Rfq;
import com.javieraviles.splitthemonolith.entity.RfqStatus;
import com.javieraviles.splitthemonolith.entity.Side;
import com.javieraviles.splitthemonolith.repository.BondRepository;
import com.javieraviles.splitthemonolith.repository.CounterpartyRepository;
import com.javieraviles.splitthemonolith.repository.RfqRepository;

/**
 * Regression test for sfind-011d0169: every API endpoint was reachable without
 * credentials and trades/credit could be changed for any counterparty.
 */
@SpringBootTest
@AutoConfigureMockMvc
class ApiAuthenticationAuthorizationTest {

	private static final String OPERATOR = "operator";
	private static final String TRADER = "acme-trader";
	private static final String OPERATOR_PASSWORD = UUID.randomUUID().toString();
	private static final String TRADER_PASSWORD = UUID.randomUUID().toString();
	private static final long ACME_ID = 1L;
	private static final String TRADER_AUTH = "Basic " + Base64.getEncoder()
			.encodeToString((TRADER + ":" + TRADER_PASSWORD).getBytes(StandardCharsets.UTF_8));
	private static final String OPERATOR_AUTH = "Basic " + Base64.getEncoder()
			.encodeToString((OPERATOR + ":" + OPERATOR_PASSWORD).getBytes(StandardCharsets.UTF_8));
	private static final String RFQ_TEMPLATE = "{\"counterpartyId\":%d,\"bondId\":2,\"notionalAmount\":1000,"
			+ "\"side\":\"BUY\",\"executionPrice\":%s}";

	@DynamicPropertySource
	static void users(final DynamicPropertyRegistry registry) {
		registry.add("spring.datasource.generate-unique-name", () -> "true");
		registry.add("rfq.security.users[0].username", () -> OPERATOR);
		registry.add("rfq.security.users[0].password", () -> "{noop}" + OPERATOR_PASSWORD);
		registry.add("rfq.security.users[0].role", () -> "OPERATOR");
		registry.add("rfq.security.users[1].username", () -> TRADER);
		registry.add("rfq.security.users[1].password", () -> "{noop}" + TRADER_PASSWORD);
		registry.add("rfq.security.users[1].role", () -> "COUNTERPARTY");
		registry.add("rfq.security.users[1].counterparty-id", () -> String.valueOf(ACME_ID));
	}

	@Autowired
	private MockMvc mvc;

	@Autowired
	private CounterpartyRepository counterpartyRepository;

	@Autowired
	private BondRepository bondRepository;

	@Autowired
	private RfqRepository rfqRepository;

	private long otherCounterpartyId;

	private long otherRfqId;

	@BeforeEach
	void createOtherCounterparty() {
		final Counterparty other = counterpartyRepository
				.save(new Counterparty("Globex Victim Fund", "549300VICTIM0000001", new BigDecimal("1000000.00")));
		otherCounterpartyId = other.getId();
		otherRfqId = rfqRepository.save(new Rfq(other, bondRepository.findById(2L).get(), new BigDecimal("1000"),
				Side.BUY, RfqStatus.EXECUTED, new BigDecimal("998"))).getId();
	}

	@Test
	void everyEndpointWithoutCredentials_returnsUnauthorized() throws Exception {
		final String json = "{}";
		final MockHttpServletRequestBuilder[] requests = {
				get("/counterparties"),
				post("/counterparties").contentType(MediaType.APPLICATION_JSON).content(json),
				get("/counterparties/" + ACME_ID),
				put("/counterparties/" + ACME_ID).contentType(MediaType.APPLICATION_JSON).content(json),
				patch("/counterparties/" + ACME_ID).contentType(MediaType.APPLICATION_JSON)
						.content("{\"amount\":\"1000000\",\"operation\":\"ADD\"}"),
				delete("/counterparties/" + otherCounterpartyId),
				get("/bonds"),
				post("/bonds").contentType(MediaType.APPLICATION_JSON).content(json),
				get("/bonds/2"),
				put("/bonds/2").contentType(MediaType.APPLICATION_JSON).content(json),
				patch("/bonds/2").contentType(MediaType.APPLICATION_JSON)
						.content("{\"amount\":\"1000000\",\"operation\":\"ADD\"}"),
				delete("/bonds/2"),
				get("/rfqs"),
				post("/rfqs").contentType(MediaType.APPLICATION_JSON).content(String.format(RFQ_TEMPLATE, ACME_ID, "0.01")),
				get("/rfqs/3"),
				delete("/rfqs/3") };
		for (final MockHttpServletRequestBuilder request : requests) {
			mvc.perform(request).andExpect(status().isUnauthorized());
		}
	}

	@Test
	void wrongPassword_returnsUnauthorized() throws Exception {
		mvc.perform(get("/bonds").header(HttpHeaders.AUTHORIZATION, "Basic " + Base64.getEncoder()
				.encodeToString((TRADER + ":not-the-password").getBytes(StandardCharsets.UTF_8))))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void counterpartyUser_executingRfqForAnotherCounterparty_isForbidden() throws Exception {
		final BigDecimal creditBefore = counterpartyRepository.findById(otherCounterpartyId).get().getAvailableCredit();

		mvc.perform(post("/rfqs").header(HttpHeaders.AUTHORIZATION, TRADER_AUTH).contentType(MediaType.APPLICATION_JSON)
				.content(String.format(RFQ_TEMPLATE, otherCounterpartyId, "0.01"))).andExpect(status().isForbidden());

		assertEquals(0, creditBefore.compareTo(counterpartyRepository.findById(otherCounterpartyId).get().getAvailableCredit()));
	}

	@Test
	void counterpartyUser_rfqIsBoundToOwnCounterparty() throws Exception {
		mvc.perform(post("/rfqs").header(HttpHeaders.AUTHORIZATION, TRADER_AUTH).contentType(MediaType.APPLICATION_JSON)
				.content("{\"bondId\":2,\"notionalAmount\":1000,\"side\":\"BUY\",\"executionPrice\":998}"))
				.andExpect(status().isCreated()).andExpect(jsonPath("$.counterpartyId", is((int) ACME_ID)));
	}

	@Test
	void counterpartyUser_cannotChangeCredit() throws Exception {
		final String credit = "{\"amount\":\"1000000\",\"operation\":\"ADD\"}";
		mvc.perform(patch("/counterparties/" + ACME_ID).header(HttpHeaders.AUTHORIZATION, TRADER_AUTH).contentType(MediaType.APPLICATION_JSON)
				.content(credit)).andExpect(status().isForbidden());
		mvc.perform(patch("/counterparties/" + otherCounterpartyId).header(HttpHeaders.AUTHORIZATION, TRADER_AUTH).contentType(MediaType.APPLICATION_JSON)
				.content(credit)).andExpect(status().isForbidden());
		mvc.perform(put("/counterparties/" + ACME_ID).header(HttpHeaders.AUTHORIZATION, TRADER_AUTH).contentType(MediaType.APPLICATION_JSON)
				.content("{\"name\":\"Acme\",\"creditLimit\":999999999,\"availableCredit\":999999999}"))
				.andExpect(status().isForbidden());
	}

	@Test
	void counterpartyUser_cannotModifyOrDeleteRecords() throws Exception {
		mvc.perform(delete("/counterparties/" + otherCounterpartyId).header(HttpHeaders.AUTHORIZATION, TRADER_AUTH)).andExpect(status().isForbidden());
		mvc.perform(post("/counterparties").header(HttpHeaders.AUTHORIZATION, TRADER_AUTH).contentType(MediaType.APPLICATION_JSON).content("{}"))
				.andExpect(status().isForbidden());
		mvc.perform(put("/bonds/2").header(HttpHeaders.AUTHORIZATION, TRADER_AUTH).contentType(MediaType.APPLICATION_JSON).content("{}"))
				.andExpect(status().isForbidden());
		mvc.perform(patch("/bonds/2").header(HttpHeaders.AUTHORIZATION, TRADER_AUTH).contentType(MediaType.APPLICATION_JSON)
				.content("{\"amount\":\"1000000\",\"operation\":\"ADD\"}")).andExpect(status().isForbidden());
		mvc.perform(post("/bonds").header(HttpHeaders.AUTHORIZATION, TRADER_AUTH).contentType(MediaType.APPLICATION_JSON).content("{}"))
				.andExpect(status().isForbidden());
		mvc.perform(delete("/bonds/2").header(HttpHeaders.AUTHORIZATION, TRADER_AUTH)).andExpect(status().isForbidden());
		mvc.perform(delete("/rfqs/3").header(HttpHeaders.AUTHORIZATION, TRADER_AUTH)).andExpect(status().isForbidden());
	}

	@Test
	void counterpartyUser_cannotReadOtherCounterparties() throws Exception {
		mvc.perform(get("/counterparties").header(HttpHeaders.AUTHORIZATION, TRADER_AUTH)).andExpect(status().isForbidden());
		mvc.perform(get("/counterparties/" + otherCounterpartyId).header(HttpHeaders.AUTHORIZATION, TRADER_AUTH)).andExpect(status().isForbidden());
		mvc.perform(get("/counterparties/" + ACME_ID).header(HttpHeaders.AUTHORIZATION, TRADER_AUTH)).andExpect(status().isOk());
		mvc.perform(get("/counterparties/").header(HttpHeaders.AUTHORIZATION, TRADER_AUTH)).andExpect(status().isForbidden());
		mvc.perform(get("/rfqs").header(HttpHeaders.AUTHORIZATION, TRADER_AUTH)).andExpect(status().isOk())
				.andExpect(jsonPath("$[*].counterpartyId", everyItem(is((int) ACME_ID))));
	}

	@Test
	void counterpartyUser_cannotTellForeignRfqsFromMissingOnes() throws Exception {
		mvc.perform(get("/rfqs/" + otherRfqId).header(HttpHeaders.AUTHORIZATION, TRADER_AUTH)).andExpect(status().isNotFound());
		mvc.perform(get("/rfqs/999999").header(HttpHeaders.AUTHORIZATION, TRADER_AUTH)).andExpect(status().isNotFound());
		mvc.perform(get("/rfqs/" + otherRfqId).header(HttpHeaders.AUTHORIZATION, OPERATOR_AUTH)).andExpect(status().isOk());
	}

	@Test
	void trailingSlashRoutes_keepTheirRoles() throws Exception {
		mvc.perform(get("/counterparties/" + ACME_ID + "/").header(HttpHeaders.AUTHORIZATION, TRADER_AUTH)).andExpect(status().isOk());
		mvc.perform(get("/bonds/").header(HttpHeaders.AUTHORIZATION, TRADER_AUTH)).andExpect(status().isOk());
		mvc.perform(post("/rfqs/").header(HttpHeaders.AUTHORIZATION, TRADER_AUTH).contentType(MediaType.APPLICATION_JSON)
				.content("{\"bondId\":2,\"notionalAmount\":1000,\"side\":\"BUY\",\"executionPrice\":998}"))
				.andExpect(status().isCreated());
		mvc.perform(post("/rfqs/").header(HttpHeaders.AUTHORIZATION, OPERATOR_AUTH).contentType(MediaType.APPLICATION_JSON)
				.content(String.format(RFQ_TEMPLATE, ACME_ID, "998"))).andExpect(status().isForbidden());
	}

	@Test
	void operator_canManageCreditButCannotTrade() throws Exception {
		mvc.perform(patch("/counterparties/" + otherCounterpartyId).header(HttpHeaders.AUTHORIZATION, OPERATOR_AUTH).contentType(MediaType.APPLICATION_JSON)
				.content("{\"amount\":\"1000\",\"operation\":\"ADD\"}")).andExpect(status().isOk());
		mvc.perform(get("/counterparties").header(HttpHeaders.AUTHORIZATION, OPERATOR_AUTH)).andExpect(status().isOk());
		mvc.perform(post("/rfqs").header(HttpHeaders.AUTHORIZATION, OPERATOR_AUTH).contentType(MediaType.APPLICATION_JSON)
				.content(String.format(RFQ_TEMPLATE, otherCounterpartyId, "998"))).andExpect(status().isForbidden());
	}
}
