package com.javieraviles.splitthemonolith.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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

import com.fasterxml.jackson.databind.ObjectMapper;

// Covers TradeConfirmationService via the API with use.confirmation.service=false (README: confirmation sent "whenever credit is added").
@SpringBootTest(properties = { "use.confirmation.service=false", "spring.datasource.generate-unique-name=true" })
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
class TradeConfirmationServiceIntegrationTest {

	@Autowired
	private MockMvc mvc;

	@Test
	void addingCredit_withConfirmationServiceToggleOff_sendsInProcessConfirmation(final CapturedOutput output)
			throws Exception {
		final String created = mvc.perform(post("/counterparties").contentType(MediaType.APPLICATION_JSON)
				.content("{\"name\":\"Fabrikam Treasury\",\"lei\":\"549300FABRIKAM00001\",\"creditLimit\":1000000.00}"))
				.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
		final long id = new ObjectMapper().readTree(created).get("id").asLong();

		mvc.perform(patch("/counterparties/" + id).contentType(MediaType.APPLICATION_JSON)
				.content("{\"amount\":\"400000.00\",\"operation\":\"ADD\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.availableCredit").value(1400000.00));

		assertThat(output.getOut())
				.contains("Trade confirmation: counterparty Fabrikam Treasury credit updated, amount 400000.00");
	}

	@Test
	void deductingCredit_sendsNoConfirmation(final CapturedOutput output) throws Exception {
		final String created = mvc.perform(post("/counterparties").contentType(MediaType.APPLICATION_JSON)
				.content("{\"name\":\"Tailspin Credit\",\"lei\":\"549300TAILSPIN00001\",\"creditLimit\":1000000.00}"))
				.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
		final long id = new ObjectMapper().readTree(created).get("id").asLong();

		mvc.perform(patch("/counterparties/" + id).contentType(MediaType.APPLICATION_JSON)
				.content("{\"amount\":\"100000.00\",\"operation\":\"DEDUCT\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.availableCredit").value(900000.00));

		assertThat(output.getOut()).doesNotContain("counterparty Tailspin Credit credit updated");
	}
}
