package com.javieraviles.splitthemonolith.controller;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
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

// Covers BondController: the /bonds rows of the README "REST Endpoints" table, including PATCH add/deduct notional and 400/404 errors.
@SpringBootTest
@AutoConfigureMockMvc
class BondControllerTest {

	private static final ObjectMapper MAPPER = new ObjectMapper();

	@Autowired
	private MockMvc mvc;

	private long createBond(final String isin, final String notional) throws Exception {
		final String body = "{\"isin\":\"" + isin + "\",\"issuer\":\"US Treasury\",\"couponRate\":2.5000,"
				+ "\"maturityDate\":\"2034-02-15\",\"availableNotional\":" + notional + "}";
		final MvcResult result = mvc.perform(post("/bonds").contentType(MediaType.APPLICATION_JSON).content(body))
				.andExpect(status().isCreated()).andReturn();
		return MAPPER.readTree(result.getResponse().getContentAsString()).get("id").asLong();
	}

	@Test
	void postBond_returnsCreatedBondWithAllFields() throws Exception {
		final String body = "{\"isin\":\"XS0000000101\",\"issuer\":\"KfW\",\"couponRate\":1.8750,"
				+ "\"maturityDate\":\"2029-06-30\",\"availableNotional\":25000000.00}";

		mvc.perform(post("/bonds").contentType(MediaType.APPLICATION_JSON).content(body))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.id").isNumber())
				.andExpect(jsonPath("$.isin", is("XS0000000101")))
				.andExpect(jsonPath("$.issuer", is("KfW")))
				.andExpect(jsonPath("$.couponRate", is(1.875)))
				.andExpect(jsonPath("$.maturityDate", is("2029-06-30")))
				.andExpect(jsonPath("$.availableNotional", is(25000000.0)));
	}

	@Test
	void getBonds_listsSeedBondAndNewlyCreatedBond() throws Exception {
		createBond("XS0000000102", "1000000.00");

		mvc.perform(get("/bonds"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[*].isin", hasItem("US912828YK15")))
				.andExpect(jsonPath("$[*].isin", hasItem("XS0000000102")));
	}

	@Test
	void getBondById_returnsThatBond() throws Exception {
		final long id = createBond("XS0000000103", "1000000.00");

		mvc.perform(get("/bonds/{id}", id))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id", is((int) id)))
				.andExpect(jsonPath("$.isin", is("XS0000000103")));
	}

	@Test
	void getBondById_unknownId_returnsNotFound() throws Exception {
		mvc.perform(get("/bonds/{id}", 987654L)).andExpect(status().isNotFound());
	}

	@Test
	void putBond_replacesAllFieldsAndPersistsThem() throws Exception {
		final long id = createBond("XS0000000104", "1000000.00");
		final String update = "{\"isin\":\"XS0000000105\",\"issuer\":\"European Investment Bank\",\"couponRate\":3.2500,"
				+ "\"maturityDate\":\"2040-01-15\",\"availableNotional\":7500000.00}";

		mvc.perform(put("/bonds/{id}", id).contentType(MediaType.APPLICATION_JSON).content(update))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id", is((int) id)));

		mvc.perform(get("/bonds/{id}", id))
				.andExpect(jsonPath("$.isin", is("XS0000000105")))
				.andExpect(jsonPath("$.issuer", is("European Investment Bank")))
				.andExpect(jsonPath("$.couponRate", is(3.25)))
				.andExpect(jsonPath("$.maturityDate", is("2040-01-15")))
				.andExpect(jsonPath("$.availableNotional", is(7500000.0)));
	}

	@Test
	void putBond_unknownId_returnsNotFound() throws Exception {
		final String update = "{\"isin\":\"XS0000000106\",\"issuer\":\"Nobody\",\"couponRate\":1.0,"
				+ "\"maturityDate\":\"2030-01-01\",\"availableNotional\":1.00}";

		mvc.perform(put("/bonds/{id}", 987654L).contentType(MediaType.APPLICATION_JSON).content(update))
				.andExpect(status().isNotFound());
	}

	@Test
	void patchBond_add_increasesAvailableNotional() throws Exception {
		final long id = createBond("XS0000000107", "1000000.00");

		mvc.perform(patch("/bonds/{id}", id).contentType(MediaType.APPLICATION_JSON)
				.content("{\"amount\":\"250000.00\",\"operation\":\"ADD\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.availableNotional", is(1250000.0)));

		mvc.perform(get("/bonds/{id}", id)).andExpect(jsonPath("$.availableNotional", is(1250000.0)));
	}

	@Test
	void patchBond_deduct_decreasesAvailableNotional() throws Exception {
		final long id = createBond("XS0000000108", "1000000.00");

		mvc.perform(patch("/bonds/{id}", id).contentType(MediaType.APPLICATION_JSON)
				.content("{\"amount\":\"400000.00\",\"operation\":\"DEDUCT\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.availableNotional", is(600000.0)));

		mvc.perform(get("/bonds/{id}", id)).andExpect(jsonPath("$.availableNotional", is(600000.0)));
	}

	@Test
	void patchBond_deductMoreThanAvailable_returnsInsufficientNotionalAndLeavesInventory() throws Exception {
		final long id = createBond("XS0000000109", "1000000.00");

		mvc.perform(patch("/bonds/{id}", id).contentType(MediaType.APPLICATION_JSON)
				.content("{\"amount\":\"1000000.01\",\"operation\":\"DEDUCT\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(status().reason("Insufficient notional"));

		mvc.perform(get("/bonds/{id}", id)).andExpect(jsonPath("$.availableNotional", is(1000000.0)));
	}

	@Test
	void patchBond_unknownOperation_returnsBadRequestAndLeavesInventory() throws Exception {
		final long id = createBond("XS0000000110", "1000000.00");

		mvc.perform(patch("/bonds/{id}", id).contentType(MediaType.APPLICATION_JSON)
				.content("{\"amount\":\"1000.00\",\"operation\":\"MULTIPLY\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(content().string("wrong operation"));

		mvc.perform(get("/bonds/{id}", id)).andExpect(jsonPath("$.availableNotional", is(1000000.0)));
	}

	@Test
	void patchBond_nonNumericAmount_returnsBadRequestAndLeavesInventory() throws Exception {
		final long id = createBond("XS0000000111", "1000000.00");

		mvc.perform(patch("/bonds/{id}", id).contentType(MediaType.APPLICATION_JSON)
				.content("{\"amount\":\"lots\",\"operation\":\"ADD\"}"))
				.andExpect(status().isBadRequest());

		mvc.perform(get("/bonds/{id}", id)).andExpect(jsonPath("$.availableNotional", is(1000000.0)));
	}

	@Test
	void patchBond_unknownId_returnsNotFound() throws Exception {
		mvc.perform(patch("/bonds/{id}", 987654L).contentType(MediaType.APPLICATION_JSON)
				.content("{\"amount\":\"1000.00\",\"operation\":\"ADD\"}"))
				.andExpect(status().isNotFound());
	}

	@Test
	void patchBond_nonJsonBody_returnsUnsupportedMediaType() throws Exception {
		final long id = createBond("XS0000000112", "1000000.00");

		mvc.perform(patch("/bonds/{id}", id).contentType(MediaType.TEXT_PLAIN).content("amount=1000&operation=ADD"))
				.andExpect(status().isUnsupportedMediaType());
	}

	@Test
	void deleteBond_removesIt() throws Exception {
		final long id = createBond("XS0000000113", "1000000.00");

		mvc.perform(delete("/bonds/{id}", id)).andExpect(status().isOk());

		mvc.perform(get("/bonds/{id}", id)).andExpect(status().isNotFound());
	}
}
