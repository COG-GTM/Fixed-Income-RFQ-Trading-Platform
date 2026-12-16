package com.javieraviles.splitthemonolith.controller;

import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.fasterxml.jackson.databind.ObjectMapper;

// Covers RfqController and its RfqDto mapping: the /rfqs rows of the README "REST Endpoints" table, README seed RFQ, and the README rule that a failed RFQ changes nothing (single transaction).
@SpringBootTest
@AutoConfigureMockMvc
class RfqControllerTest {

	private static final ObjectMapper MAPPER = new ObjectMapper();

	private static final String COUNTERPARTY_JSON = "{\"name\":\"%s\",\"lei\":\"5493000RFQTEST000001\",\"creditLimit\":%s}";

	private static final String BOND_JSON = "{\"isin\":\"%s\",\"issuer\":\"US Treasury\",\"couponRate\":3.0000,"
			+ "\"maturityDate\":\"2033-08-15\",\"availableNotional\":%s}";

	private static final String RFQ_JSON = "{\"counterpartyId\":%d,\"bondId\":%d,\"notionalAmount\":%s,"
			+ "\"side\":\"%s\",\"executionPrice\":%s}";

	@Autowired
	private MockMvc mvc;

	private long postAndReadId(final String path, final String body) throws Exception {
		final MvcResult result = mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(body))
				.andExpect(status().isCreated()).andReturn();
		return MAPPER.readTree(result.getResponse().getContentAsString()).get("id").asLong();
	}

	@Test
	void getRfqs_includesSeedExecutedRfq() throws Exception {
		mvc.perform(get("/rfqs"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[?(@.side == 'BUY' && @.status == 'EXECUTED' && @.notionalAmount == 5000000.0"
						+ " && @.executionPrice == 4987500.0)]", not(empty())));
	}

	@Test
	void postRfq_returnsCreatedExecutedRfqAndUpdatesInventoryAndCredit() throws Exception {
		final long cpId = postAndReadId("/counterparties", String.format(COUNTERPARTY_JSON, "Granite Rock Capital", "10000000.00"));
		final long bondId = postAndReadId("/bonds", String.format(BOND_JSON, "XS0000000201", "8000000.00"));

		mvc.perform(post("/rfqs").contentType(MediaType.APPLICATION_JSON)
				.content(String.format(RFQ_JSON, cpId, bondId, "3000000.00", "BUY", "2992500.00")))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.id").isNumber())
				.andExpect(jsonPath("$.counterpartyId", is((int) cpId)))
				.andExpect(jsonPath("$.bondId", is((int) bondId)))
				.andExpect(jsonPath("$.notionalAmount", is(3000000.0)))
				.andExpect(jsonPath("$.side", is("BUY")))
				.andExpect(jsonPath("$.status", is("EXECUTED")))
				.andExpect(jsonPath("$.executionPrice", is(2992500.0)))
				.andExpect(jsonPath("$.createdAt", notNullValue()));

		mvc.perform(get("/bonds/{id}", bondId)).andExpect(jsonPath("$.availableNotional", is(5000000.0)));
		mvc.perform(get("/counterparties/{id}", cpId)).andExpect(jsonPath("$.availableCredit", is(7007500.0)));
	}

	@Test
	void postRfq_statusIsSetByServerNotClient() throws Exception {
		final long cpId = postAndReadId("/counterparties", String.format(COUNTERPARTY_JSON, "Status Probe Fund", "10000000.00"));
		final long bondId = postAndReadId("/bonds", String.format(BOND_JSON, "XS0000000202", "8000000.00"));
		final String body = "{\"counterpartyId\":" + cpId + ",\"bondId\":" + bondId
				+ ",\"notionalAmount\":1000000.00,\"side\":\"SELL\",\"status\":\"REJECTED\",\"executionPrice\":1001000.00}";

		mvc.perform(post("/rfqs").contentType(MediaType.APPLICATION_JSON).content(body))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.side", is("SELL")))
				.andExpect(jsonPath("$.status", is("EXECUTED")));
	}

	@Test
	void postRfq_insufficientCredit_returnsBadRequestAndChangesNothing() throws Exception {
		final long cpId = postAndReadId("/counterparties", String.format(COUNTERPARTY_JSON, "Tiny Credit Fund", "100000.00"));
		final long bondId = postAndReadId("/bonds", String.format(BOND_JSON, "XS0000000203", "8000000.00"));

		mvc.perform(post("/rfqs").contentType(MediaType.APPLICATION_JSON)
				.content(String.format(RFQ_JSON, cpId, bondId, "1000000.00", "BUY", "998000.00")))
				.andExpect(status().isBadRequest())
				.andExpect(status().reason("Insufficient credit"));

		mvc.perform(get("/bonds/{id}", bondId)).andExpect(jsonPath("$.availableNotional", is(8000000.0)));
		mvc.perform(get("/counterparties/{id}", cpId)).andExpect(jsonPath("$.availableCredit", is(100000.0)));
		mvc.perform(get("/rfqs")).andExpect(jsonPath("$[?(@.bondId == " + bondId + ")]", empty()));
	}

	@Test
	void postRfq_unknownSide_returnsBadRequest() throws Exception {
		final long cpId = postAndReadId("/counterparties", String.format(COUNTERPARTY_JSON, "Side Probe Fund", "10000000.00"));
		final long bondId = postAndReadId("/bonds", String.format(BOND_JSON, "XS0000000204", "8000000.00"));

		mvc.perform(post("/rfqs").contentType(MediaType.APPLICATION_JSON)
				.content(String.format(RFQ_JSON, cpId, bondId, "1000000.00", "HOLD", "998000.00")))
				.andExpect(status().isBadRequest());

		mvc.perform(get("/bonds/{id}", bondId)).andExpect(jsonPath("$.availableNotional", is(8000000.0)));
	}

	@Test
	void getRfqById_returnsThatRfq() throws Exception {
		final long cpId = postAndReadId("/counterparties", String.format(COUNTERPARTY_JSON, "Lookup Fund", "10000000.00"));
		final long bondId = postAndReadId("/bonds", String.format(BOND_JSON, "XS0000000205", "8000000.00"));
		final long rfqId = postAndReadId("/rfqs", String.format(RFQ_JSON, cpId, bondId, "2000000.00", "BUY", "1995000.00"));

		mvc.perform(get("/rfqs/{id}", rfqId))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id", is((int) rfqId)))
				.andExpect(jsonPath("$.counterpartyId", is((int) cpId)))
				.andExpect(jsonPath("$.bondId", is((int) bondId)))
				.andExpect(jsonPath("$.notionalAmount", is(2000000.0)))
				.andExpect(jsonPath("$.executionPrice", is(1995000.0)))
				.andExpect(jsonPath("$.status", is("EXECUTED")))
				.andExpect(jsonPath("$.createdAt", notNullValue()));
	}

	@Test
	void getRfqById_unknownId_returnsNotFound() throws Exception {
		mvc.perform(get("/rfqs/{id}", 987654L)).andExpect(status().isNotFound());
	}

	@Test
	void deleteRfq_removesIt() throws Exception {
		final long cpId = postAndReadId("/counterparties", String.format(COUNTERPARTY_JSON, "Delete Probe Fund", "10000000.00"));
		final long bondId = postAndReadId("/bonds", String.format(BOND_JSON, "XS0000000206", "8000000.00"));
		final long rfqId = postAndReadId("/rfqs", String.format(RFQ_JSON, cpId, bondId, "1000000.00", "BUY", "998000.00"));

		mvc.perform(delete("/rfqs/{id}", rfqId)).andExpect(status().isOk());

		mvc.perform(get("/rfqs/{id}", rfqId)).andExpect(status().isNotFound());
	}
}
