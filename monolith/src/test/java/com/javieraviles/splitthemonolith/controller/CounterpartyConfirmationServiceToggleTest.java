package com.javieraviles.splitthemonolith.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.result.MockMvcResultMatchers;
import org.springframework.web.client.RestTemplate;

import com.fasterxml.jackson.databind.ObjectMapper;

// Covers CounterpartyController's use.confirmation.service=true branch (README feature toggle): adding credit posts the confirmation to ConfirmationMS over HTTP.
@SpringBootTest(properties = { "use.confirmation.service=true", "confirmationms.url=http://confirmationms.test/",
		"spring.datasource.generate-unique-name=true" })
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
class CounterpartyConfirmationServiceToggleTest {

	private static final ObjectMapper MAPPER = new ObjectMapper();

	@Autowired
	private MockMvc mvc;

	@Autowired
	private RestTemplate restTemplate;

	private MockRestServiceServer confirmationMs;

	@BeforeEach
	void bindConfirmationMs() {
		confirmationMs = MockRestServiceServer.bindTo(restTemplate).build();
	}

	private long createCounterparty(final String name) throws Exception {
		final String body = "{\"name\":\"" + name + "\",\"lei\":\"5493000TOGGLE0000001\",\"creditLimit\":2000000.00}";
		final MvcResult result = mvc
				.perform(post("/counterparties").contentType(MediaType.APPLICATION_JSON).content(body))
				.andExpect(status().isCreated()).andReturn();
		return MAPPER.readTree(result.getResponse().getContentAsString()).get("id").asLong();
	}

	@Test
	void patchAdd_postsConfirmationToConfirmationMsInsteadOfLoggingIt(final CapturedOutput output) throws Exception {
		final long id = createCounterparty("Westfield Holdings");
		confirmationMs.expect(requestTo("http://confirmationms.test/confirmations/"))
				.andExpect(method(HttpMethod.POST))
				.andExpect(content().contentType(MediaType.APPLICATION_JSON))
				.andExpect(jsonPath("$.counterpartyName", is("Westfield Holdings")))
				.andExpect(jsonPath("$.creditAmount", is(750000.0)))
				.andRespond(withSuccess());

		mvc.perform(patch("/counterparties/{id}", id).contentType(MediaType.APPLICATION_JSON)
				.content("{\"amount\":\"750000.00\",\"operation\":\"ADD\"}"))
				.andExpect(status().isOk())
				.andExpect(MockMvcResultMatchers.jsonPath("$.availableCredit", is(2750000.0)));

		confirmationMs.verify();
		assertThat(output.getOut()).doesNotContain("Trade confirmation: counterparty Westfield Holdings");
	}

	@Test
	void patchDeduct_sendsNoConfirmation() throws Exception {
		final long id = createCounterparty("Quiet Deduct Fund");

		mvc.perform(patch("/counterparties/{id}", id).contentType(MediaType.APPLICATION_JSON)
				.content("{\"amount\":\"100000.00\",\"operation\":\"DEDUCT\"}"))
				.andExpect(status().isOk())
				.andExpect(MockMvcResultMatchers.jsonPath("$.availableCredit", is(1900000.0)));

		confirmationMs.verify();
	}
}
