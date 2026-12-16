package com.javieraviles.splitthemonolith.controller;

import static org.assertj.core.api.Assertions.assertThat;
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
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.fasterxml.jackson.databind.ObjectMapper;

// Covers CounterpartyController: the /counterparties rows of the README "REST Endpoints" table, and the README rule that adding credit sends a trade confirmation (in-process path, use.confirmation.service=false).
@SpringBootTest(properties = { "use.confirmation.service=false", "spring.datasource.generate-unique-name=true" })
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
class CounterpartyControllerTest {

	private static final ObjectMapper MAPPER = new ObjectMapper();

	@Autowired
	private MockMvc mvc;

	private long createCounterparty(final String name, final String creditLimit) throws Exception {
		final String body = "{\"name\":\"" + name + "\",\"lei\":\"5493000TESTLEI000001\",\"creditLimit\":" + creditLimit
				+ "}";
		final MvcResult result = mvc
				.perform(post("/counterparties").contentType(MediaType.APPLICATION_JSON).content(body))
				.andExpect(status().isCreated()).andReturn();
		return MAPPER.readTree(result.getResponse().getContentAsString()).get("id").asLong();
	}

	@Test
	void postCounterparty_withoutAvailableCredit_startsWithFullCreditLimitAvailable() throws Exception {
		final String body = "{\"name\":\"Harbor Pension Fund\",\"lei\":\"5493000HARBOR0000001\",\"creditLimit\":15000000.00}";

		mvc.perform(post("/counterparties").contentType(MediaType.APPLICATION_JSON).content(body))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.id").isNumber())
				.andExpect(jsonPath("$.name", is("Harbor Pension Fund")))
				.andExpect(jsonPath("$.lei", is("5493000HARBOR0000001")))
				.andExpect(jsonPath("$.creditLimit", is(15000000.0)))
				.andExpect(jsonPath("$.availableCredit", is(15000000.0)));
	}

	@Test
	void getCounterparties_listsSeedAndNewlyCreatedCounterparty() throws Exception {
		createCounterparty("Lakeside Capital", "1000000.00");

		mvc.perform(get("/counterparties"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[*].name", hasItem("Acme Asset Management")))
				.andExpect(jsonPath("$[*].name", hasItem("Lakeside Capital")));
	}

	@Test
	void getCounterpartyById_returnsThatCounterparty() throws Exception {
		final long id = createCounterparty("Ridgeway Partners", "1000000.00");

		mvc.perform(get("/counterparties/{id}", id))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id", is((int) id)))
				.andExpect(jsonPath("$.name", is("Ridgeway Partners")));
	}

	@Test
	void getCounterpartyById_unknownId_returnsNotFound() throws Exception {
		mvc.perform(get("/counterparties/{id}", 987654L)).andExpect(status().isNotFound());
	}

	@Test
	void putCounterparty_replacesAllFieldsAndPersistsThem() throws Exception {
		final long id = createCounterparty("Old Name Fund", "1000000.00");
		final String update = "{\"name\":\"New Name Fund\",\"lei\":\"5493000NEWNAME000001\","
				+ "\"creditLimit\":3000000.00,\"availableCredit\":2500000.00}";

		mvc.perform(put("/counterparties/{id}", id).contentType(MediaType.APPLICATION_JSON).content(update))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id", is((int) id)));

		mvc.perform(get("/counterparties/{id}", id))
				.andExpect(jsonPath("$.name", is("New Name Fund")))
				.andExpect(jsonPath("$.lei", is("5493000NEWNAME000001")))
				.andExpect(jsonPath("$.creditLimit", is(3000000.0)))
				.andExpect(jsonPath("$.availableCredit", is(2500000.0)));
	}

	@Test
	void putCounterparty_unknownId_returnsNotFound() throws Exception {
		final String update = "{\"name\":\"Nobody Fund\",\"lei\":\"5493000NOBODY0000001\","
				+ "\"creditLimit\":1.00,\"availableCredit\":1.00}";

		mvc.perform(put("/counterparties/{id}", 987654L).contentType(MediaType.APPLICATION_JSON).content(update))
				.andExpect(status().isNotFound());
	}

	@Test
	void patchCounterparty_add_increasesCreditAndSendsTradeConfirmation(final CapturedOutput output) throws Exception {
		final long id = createCounterparty("Northwind Capital", "2000000.00");

		mvc.perform(patch("/counterparties/{id}", id).contentType(MediaType.APPLICATION_JSON)
				.content("{\"amount\":\"1000000.00\",\"operation\":\"ADD\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.availableCredit", is(3000000.0)));

		mvc.perform(get("/counterparties/{id}", id)).andExpect(jsonPath("$.availableCredit", is(3000000.0)));
		assertThat(output.getOut())
				.contains("Trade confirmation: counterparty Northwind Capital credit updated, amount 1000000.00");
	}

	@Test
	void patchCounterparty_deduct_decreasesCreditWithoutTradeConfirmation(final CapturedOutput output)
			throws Exception {
		final long id = createCounterparty("Southgate Advisors", "2000000.00");

		mvc.perform(patch("/counterparties/{id}", id).contentType(MediaType.APPLICATION_JSON)
				.content("{\"amount\":\"500000.00\",\"operation\":\"DEDUCT\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.availableCredit", is(1500000.0)));

		mvc.perform(get("/counterparties/{id}", id)).andExpect(jsonPath("$.availableCredit", is(1500000.0)));
		assertThat(output.getOut()).doesNotContain("Trade confirmation: counterparty Southgate Advisors");
	}

	@Test
	void patchCounterparty_deductMoreThanAvailable_returnsInsufficientCreditAndLeavesCredit() throws Exception {
		final long id = createCounterparty("Thin Margin LLC", "2000000.00");

		mvc.perform(patch("/counterparties/{id}", id).contentType(MediaType.APPLICATION_JSON)
				.content("{\"amount\":\"2000000.01\",\"operation\":\"DEDUCT\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(status().reason("Insufficient credit"));

		mvc.perform(get("/counterparties/{id}", id)).andExpect(jsonPath("$.availableCredit", is(2000000.0)));
	}

	@Test
	void patchCounterparty_unknownOperation_returnsBadRequestWithoutConfirmation(final CapturedOutput output)
			throws Exception {
		final long id = createCounterparty("Eastbrook Trust", "2000000.00");

		mvc.perform(patch("/counterparties/{id}", id).contentType(MediaType.APPLICATION_JSON)
				.content("{\"amount\":\"1000.00\",\"operation\":\"add\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(content().string("wrong operation"));

		mvc.perform(get("/counterparties/{id}", id)).andExpect(jsonPath("$.availableCredit", is(2000000.0)));
		assertThat(output.getOut()).doesNotContain("Trade confirmation: counterparty Eastbrook Trust");
	}

	@Test
	void patchCounterparty_unknownId_returnsNotFound() throws Exception {
		mvc.perform(patch("/counterparties/{id}", 987654L).contentType(MediaType.APPLICATION_JSON)
				.content("{\"amount\":\"1000.00\",\"operation\":\"ADD\"}"))
				.andExpect(status().isNotFound());
	}

	@Test
	void deleteCounterparty_removesIt() throws Exception {
		final long id = createCounterparty("Short Lived Fund", "1000000.00");

		mvc.perform(delete("/counterparties/{id}", id)).andExpect(status().isOk());

		mvc.perform(get("/counterparties/{id}", id)).andExpect(status().isNotFound());
	}
}
