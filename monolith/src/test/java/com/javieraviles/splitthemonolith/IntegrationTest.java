package com.javieraviles.splitthemonolith;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.javieraviles.splitthemonolith.dto.RfqDto;
import com.javieraviles.splitthemonolith.entity.Bond;
import com.javieraviles.splitthemonolith.entity.Counterparty;
import com.javieraviles.splitthemonolith.entity.Side;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
public class IntegrationTest {

	@Autowired
	private MockMvc mvc;

	private static final ObjectMapper MAPPER = new ObjectMapper()
			.registerModule(new JavaTimeModule());

	@Test
	public void givenOneCounterparty_whenGetCounterparties_thenReturnJsonArray() throws Exception {
		final Counterparty cp = new Counterparty("Acme Asset Management",
				"549300ACME00000001", new BigDecimal("10000000.00"));
		mvc.perform(post("/counterparties").content(asJsonString(cp))
				.contentType(MediaType.APPLICATION_JSON)).andExpect(status().isCreated());

		mvc.perform(get("/counterparties").contentType(MediaType.APPLICATION_JSON)).andExpect(status().isOk())
				.andExpect(jsonPath("$[*].name", hasItem("Acme Asset Management")));
	}

	@Test
	public void givenOneBond_whenGetBonds_thenReturnJsonArray() throws Exception {
		final Bond bond = new Bond("US912828LM23", "US Treasury",
				new BigDecimal("2.8750"), LocalDate.of(2030, 11, 15),
				new BigDecimal("80000000.00"));
		mvc.perform(post("/bonds").content(asJsonString(bond))
				.contentType(MediaType.APPLICATION_JSON)).andExpect(status().isCreated());

		mvc.perform(get("/bonds").contentType(MediaType.APPLICATION_JSON)).andExpect(status().isOk())
				.andExpect(jsonPath("$[*].isin", hasItem("US912828LM23")));
	}

	@Test
	public void whenExecuteRfq_thenReturnCreated() throws Exception {
		final Counterparty cp = new Counterparty("Fidelity Investments",
				"549300FIDELITY00001", new BigDecimal("20000000.00"));
		final Bond bond = new Bond("US912828ZT09", "US Treasury",
				new BigDecimal("3.1250"), LocalDate.of(2032, 5, 15),
				new BigDecimal("50000000.00"));

		MvcResult resultCp = mvc.perform(post("/counterparties").content(asJsonString(cp))
				.contentType(MediaType.APPLICATION_JSON).accept(MediaType.APPLICATION_JSON))
				.andExpect(status().isCreated()).andReturn();

		MvcResult resultBond = mvc.perform(post("/bonds").content(asJsonString(bond))
				.contentType(MediaType.APPLICATION_JSON).accept(MediaType.APPLICATION_JSON))
				.andExpect(status().isCreated()).andReturn();

		final long cpId = extractId(resultCp);
		final long bondId = extractId(resultBond);

		final RfqDto rfq = new RfqDto();
		rfq.setCounterpartyId(cpId);
		rfq.setBondId(bondId);
		rfq.setNotionalAmount(new BigDecimal("1000000.00"));
		rfq.setSide(Side.BUY);
		rfq.setExecutionPrice(new BigDecimal("998750.00"));

		mvc.perform(post("/rfqs").content(asJsonString(rfq)).contentType(MediaType.APPLICATION_JSON)
				.accept(MediaType.APPLICATION_JSON)).andExpect(status().isCreated())
				.andExpect(jsonPath("$.status", is("EXECUTED")));
	}

	@Test
	public void whenExecuteRfq_withInsufficientNotional_thenReturnBadRequest() throws Exception {
		final Counterparty cp = new Counterparty("BlackRock Fund Advisors",
				"549300BLACKROCK0001", new BigDecimal("30000000.00"));
		final Bond bond = new Bond("US912828AB12", "US Treasury",
				new BigDecimal("2.5000"), LocalDate.of(2031, 8, 15),
				new BigDecimal("2000000.00"));

		MvcResult resultCp = mvc.perform(post("/counterparties").content(asJsonString(cp))
				.contentType(MediaType.APPLICATION_JSON).accept(MediaType.APPLICATION_JSON))
				.andExpect(status().isCreated()).andReturn();

		MvcResult resultBond = mvc.perform(post("/bonds").content(asJsonString(bond))
				.contentType(MediaType.APPLICATION_JSON).accept(MediaType.APPLICATION_JSON))
				.andExpect(status().isCreated()).andReturn();

		final long cpId = extractId(resultCp);
		final long bondId = extractId(resultBond);

		final RfqDto rfq = new RfqDto();
		rfq.setCounterpartyId(cpId);
		rfq.setBondId(bondId);
		rfq.setNotionalAmount(new BigDecimal("5000000.00"));
		rfq.setSide(Side.BUY);
		rfq.setExecutionPrice(new BigDecimal("4993750.00"));

		mvc.perform(post("/rfqs").content(asJsonString(rfq)).contentType(MediaType.APPLICATION_JSON)
				.accept(MediaType.APPLICATION_JSON)).andExpect(status().isBadRequest())
				.andExpect(status().reason(containsString("Insufficient notional")));
	}

	@Test
	public void whenExecuteRfq_withInsufficientCredit_thenReturnBadRequest() throws Exception {
		final Counterparty cp = new Counterparty("Small Fund LLC",
				"549300SMALLFUND001", new BigDecimal("500000.00"));
		final Bond bond = new Bond("US912828CD34", "US Treasury",
				new BigDecimal("3.0000"), LocalDate.of(2033, 2, 15),
				new BigDecimal("50000000.00"));

		MvcResult resultCp = mvc.perform(post("/counterparties").content(asJsonString(cp))
				.contentType(MediaType.APPLICATION_JSON).accept(MediaType.APPLICATION_JSON))
				.andExpect(status().isCreated()).andReturn();

		MvcResult resultBond = mvc.perform(post("/bonds").content(asJsonString(bond))
				.contentType(MediaType.APPLICATION_JSON).accept(MediaType.APPLICATION_JSON))
				.andExpect(status().isCreated()).andReturn();

		final long cpId = extractId(resultCp);
		final long bondId = extractId(resultBond);

		final RfqDto rfq = new RfqDto();
		rfq.setCounterpartyId(cpId);
		rfq.setBondId(bondId);
		rfq.setNotionalAmount(new BigDecimal("1000000.00"));
		rfq.setSide(Side.SELL);
		rfq.setExecutionPrice(new BigDecimal("999000.00"));

		mvc.perform(post("/rfqs").content(asJsonString(rfq)).contentType(MediaType.APPLICATION_JSON)
				.accept(MediaType.APPLICATION_JSON)).andExpect(status().isBadRequest())
				.andExpect(status().reason(containsString("Insufficient credit")));
	}

	@Test
	public void whenExecuteRfq_withNonExistentCounterparty_thenReturnNotFound() throws Exception {
		final Bond bond = new Bond("US912828GH78", "US Treasury",
				new BigDecimal("2.7500"), LocalDate.of(2031, 6, 15),
				new BigDecimal("10000000.00"));
		MvcResult resultBond = mvc.perform(post("/bonds").content(asJsonString(bond))
				.contentType(MediaType.APPLICATION_JSON)).andExpect(status().isCreated()).andReturn();

		final RfqDto rfq = new RfqDto();
		rfq.setCounterpartyId(9999L);
		rfq.setBondId(extractId(resultBond));
		rfq.setNotionalAmount(new BigDecimal("1000000.00"));
		rfq.setSide(Side.BUY);
		rfq.setExecutionPrice(new BigDecimal("998750.00"));

		mvc.perform(post("/rfqs").content(asJsonString(rfq)).contentType(MediaType.APPLICATION_JSON)
				.accept(MediaType.APPLICATION_JSON)).andExpect(status().isNotFound());
	}

	@Test
	public void whenExecuteRfq_withNonExistentBond_thenReturnNotFound() throws Exception {
		final Counterparty cp = new Counterparty("Vanguard Group",
				"549300VANGUARD0001", new BigDecimal("10000000.00"));
		MvcResult resultCp = mvc.perform(post("/counterparties").content(asJsonString(cp))
				.contentType(MediaType.APPLICATION_JSON)).andExpect(status().isCreated()).andReturn();

		final RfqDto rfq = new RfqDto();
		rfq.setCounterpartyId(extractId(resultCp));
		rfq.setBondId(9999L);
		rfq.setNotionalAmount(new BigDecimal("1000000.00"));
		rfq.setSide(Side.BUY);
		rfq.setExecutionPrice(new BigDecimal("998750.00"));

		mvc.perform(post("/rfqs").content(asJsonString(rfq)).contentType(MediaType.APPLICATION_JSON)
				.accept(MediaType.APPLICATION_JSON)).andExpect(status().isNotFound());
	}

	@Test
	public void givenBond_whenGetUpdatePatchAndDeleteBond_thenOk() throws Exception {
		final Bond bond = new Bond("US912828EF56", "US Treasury",
				new BigDecimal("2.8750"), LocalDate.of(2030, 11, 15),
				new BigDecimal("90000000.00"));
		MvcResult result = mvc.perform(post("/bonds").content(asJsonString(bond))
				.contentType(MediaType.APPLICATION_JSON)).andExpect(status().isCreated()).andReturn();
		final long bondId = extractId(result);

		mvc.perform(get("/bonds/" + bondId).contentType(MediaType.APPLICATION_JSON))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.isin", is("US912828EF56")));

		final Bond updated = new Bond("US912828EF56", "US Treasury Updated",
				new BigDecimal("2.8750"), LocalDate.of(2030, 11, 15),
				new BigDecimal("90000000.00"));
		mvc.perform(put("/bonds/" + bondId).content(asJsonString(updated))
				.contentType(MediaType.APPLICATION_JSON)).andExpect(status().isOk())
				.andExpect(jsonPath("$.issuer", is("US Treasury Updated")));

		mvc.perform(patch("/bonds/" + bondId).content("{\"operation\":\"ADD\",\"amount\":\"1000.00\"}")
				.contentType(MediaType.APPLICATION_JSON)).andExpect(status().isOk())
				.andExpect(jsonPath("$.availableNotional", is(90001000.00)));

		mvc.perform(patch("/bonds/" + bondId).content("{\"operation\":\"DEDUCT\",\"amount\":\"1000.00\"}")
				.contentType(MediaType.APPLICATION_JSON)).andExpect(status().isOk())
				.andExpect(jsonPath("$.availableNotional", is(90000000.00)));

		mvc.perform(patch("/bonds/" + bondId).content("{\"operation\":\"BOGUS\",\"amount\":\"abc\"}")
				.contentType(MediaType.APPLICATION_JSON)).andExpect(status().isBadRequest());

		mvc.perform(delete("/bonds/" + bondId)).andExpect(status().isOk());
		mvc.perform(get("/bonds/" + bondId)).andExpect(status().isNotFound());
	}

	@Test
	public void whenGetUpdatePatchBondNotFound_thenReturnNotFoundOrBadRequest() throws Exception {
		mvc.perform(get("/bonds/9999")).andExpect(status().isNotFound());
		mvc.perform(put("/bonds/9999").content(asJsonString(new Bond()))
				.contentType(MediaType.APPLICATION_JSON)).andExpect(status().isNotFound());
		mvc.perform(patch("/bonds/9999").content("{\"operation\":\"ADD\",\"amount\":\"1.00\"}")
				.contentType(MediaType.APPLICATION_JSON)).andExpect(status().isNotFound());
	}

	@Test
	public void givenCounterparty_whenGetUpdatePatchAndDelete_thenOk() throws Exception {
		final Counterparty cp = new Counterparty("Acme AM",
				"549300EXAMPLE12345678", new BigDecimal("60000000.00"));
		MvcResult result = mvc.perform(post("/counterparties").content(asJsonString(cp))
				.contentType(MediaType.APPLICATION_JSON)).andExpect(status().isCreated()).andReturn();
		final long cpId = extractId(result);

		mvc.perform(get("/counterparties/" + cpId).contentType(MediaType.APPLICATION_JSON))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.name", is("Acme AM")));

		final Counterparty updated = new Counterparty("Acme AM",
				"549300EXAMPLE12345678", new BigDecimal("60000000.00"));
		updated.setAvailableCredit(new BigDecimal("55000000.00"));
		mvc.perform(put("/counterparties/" + cpId).content(asJsonString(updated))
				.contentType(MediaType.APPLICATION_JSON)).andExpect(status().isOk())
				.andExpect(jsonPath("$.name", is("Acme AM")));

		mvc.perform(patch("/counterparties/" + cpId)
				.content("{\"operation\":\"ADD\",\"amount\":\"5000000.00\"}")
				.contentType(MediaType.APPLICATION_JSON)).andExpect(status().isOk())
				.andExpect(jsonPath("$.availableCredit", is(60000000.00)));

		mvc.perform(patch("/counterparties/" + cpId)
				.content("{\"operation\":\"DEDUCT\",\"amount\":\"5000000.00\"}")
				.contentType(MediaType.APPLICATION_JSON)).andExpect(status().isOk())
				.andExpect(jsonPath("$.availableCredit", is(55000000.00)));

		mvc.perform(patch("/counterparties/" + cpId)
				.content("{\"operation\":\"BOGUS\",\"amount\":\"xyz\"}")
				.contentType(MediaType.APPLICATION_JSON)).andExpect(status().isBadRequest());

		mvc.perform(delete("/counterparties/" + cpId)).andExpect(status().isOk());
		mvc.perform(get("/counterparties/" + cpId)).andExpect(status().isNotFound());
	}

	@Test
	public void whenGetUpdatePatchCounterpartyNotFound_thenReturnNotFoundOrBadRequest() throws Exception {
		mvc.perform(get("/counterparties/9999")).andExpect(status().isNotFound());
		mvc.perform(put("/counterparties/9999").content(asJsonString(new Counterparty()))
				.contentType(MediaType.APPLICATION_JSON)).andExpect(status().isNotFound());
		mvc.perform(patch("/counterparties/9999").content("{\"operation\":\"ADD\",\"amount\":\"1.00\"}")
				.contentType(MediaType.APPLICATION_JSON)).andExpect(status().isNotFound());
	}

	@Test
	public void givenRfqs_whenGetAllGetOneAndDelete_thenOk() throws Exception {
		final Counterparty cp = new Counterparty("PIMCO",
				"549300PIMCO0000001", new BigDecimal("20000000.00"));
		final Bond bond = new Bond("US912828JK90", "US Treasury",
				new BigDecimal("3.0000"), LocalDate.of(2032, 1, 15),
				new BigDecimal("30000000.00"));
		MvcResult resultCp = mvc.perform(post("/counterparties").content(asJsonString(cp))
				.contentType(MediaType.APPLICATION_JSON)).andExpect(status().isCreated()).andReturn();
		MvcResult resultBond = mvc.perform(post("/bonds").content(asJsonString(bond))
				.contentType(MediaType.APPLICATION_JSON)).andExpect(status().isCreated()).andReturn();

		final RfqDto rfq = new RfqDto();
		rfq.setCounterpartyId(extractId(resultCp));
		rfq.setBondId(extractId(resultBond));
		rfq.setNotionalAmount(new BigDecimal("500000.00"));
		rfq.setSide(Side.BUY);
		rfq.setExecutionPrice(new BigDecimal("499000.00"));
		MvcResult resultRfq = mvc.perform(post("/rfqs").content(asJsonString(rfq))
				.contentType(MediaType.APPLICATION_JSON)).andExpect(status().isCreated())
				.andExpect(jsonPath("$.status", is("EXECUTED"))).andReturn();
		final long rfqId = extractId(resultRfq);

		mvc.perform(get("/rfqs").contentType(MediaType.APPLICATION_JSON)).andExpect(status().isOk())
				.andExpect(jsonPath("$[*].id", hasItem((int) rfqId)));

		mvc.perform(get("/rfqs/" + rfqId).contentType(MediaType.APPLICATION_JSON)).andExpect(status().isOk())
				.andExpect(jsonPath("$.side", is("BUY")));

		mvc.perform(delete("/rfqs/" + rfqId)).andExpect(status().isOk());
		mvc.perform(get("/rfqs/" + rfqId)).andExpect(status().isNotFound());
	}

	private static long extractId(final MvcResult result) throws Exception {
		final JsonNode node = MAPPER.readTree(result.getResponse().getContentAsString());
		return node.get("id").asLong();
	}

	private static String asJsonString(final Object obj) {
		try {
			return MAPPER.writeValueAsString(obj);
		} catch (Exception e) {
			throw new RuntimeException(e);
		}
	}

}
