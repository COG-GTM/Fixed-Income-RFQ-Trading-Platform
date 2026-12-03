package com.javieraviles.splitthemonolith.controller;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.javieraviles.splitthemonolith.dto.TradeConfirmationDto;
import com.javieraviles.splitthemonolith.entity.Counterparty;
import com.javieraviles.splitthemonolith.repository.CounterpartyRepository;
import com.javieraviles.splitthemonolith.restclient.TradeConfirmationMicroserviceClient;
import com.javieraviles.splitthemonolith.service.TradeConfirmationService;

@ExtendWith(MockitoExtension.class)
class CounterpartyControllerTest {

	@Mock
	private CounterpartyRepository repository;

	@Mock
	private TradeConfirmationService tradeConfirmationService;

	@Mock
	private TradeConfirmationMicroserviceClient confirmationMsClient;

	@InjectMocks
	private CounterpartyController controller;

	private MockMvc mvc;
	private Counterparty counterparty;

	@BeforeEach
	void setUp() {
		mvc = MockMvcBuilders.standaloneSetup(controller).build();
		counterparty = new Counterparty("Acme Asset Management", "549300EXAMPLE12345678",
				new BigDecimal("1000000.00"));
	}

	@Test
	void getAllReturnsCounterparties() throws Exception {
		when(repository.findAll()).thenReturn(Arrays.asList(counterparty));

		mvc.perform(get("/counterparties")).andExpect(status().isOk())
				.andExpect(jsonPath("$", hasSize(1)))
				.andExpect(jsonPath("$[0].name", is("Acme Asset Management")));
	}

	@Test
	void createCounterpartyReturnsCreated() throws Exception {
		when(repository.save(any(Counterparty.class))).thenAnswer(inv -> inv.getArgument(0));

		mvc.perform(post("/counterparties").contentType(MediaType.APPLICATION_JSON)
				.content("{\"name\":\"Fidelity Investments\",\"lei\":\"549300FIDELITY00001\",\"creditLimit\":20000000}"))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.name", is("Fidelity Investments")))
				.andExpect(jsonPath("$.creditLimit", is(20000000)));
	}

	@Test
	void getOneReturnsCounterparty() throws Exception {
		when(repository.findById(1L)).thenReturn(Optional.of(counterparty));

		mvc.perform(get("/counterparties/1")).andExpect(status().isOk())
				.andExpect(jsonPath("$.lei", is("549300EXAMPLE12345678")));
	}

	@Test
	void getOneUnknownReturnsNotFound() throws Exception {
		when(repository.findById(99L)).thenReturn(Optional.empty());

		mvc.perform(get("/counterparties/99")).andExpect(status().isNotFound());
	}

	@Test
	void updateCounterpartyReplacesFields() throws Exception {
		when(repository.findById(1L)).thenReturn(Optional.of(counterparty));
		when(repository.save(any(Counterparty.class))).thenAnswer(inv -> inv.getArgument(0));

		mvc.perform(put("/counterparties/1").contentType(MediaType.APPLICATION_JSON)
				.content("{\"name\":\"Renamed Fund\",\"lei\":\"549300RENAMED000001\","
						+ "\"creditLimit\":300,\"availableCredit\":200}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.name", is("Renamed Fund")))
				.andExpect(jsonPath("$.lei", is("549300RENAMED000001")))
				.andExpect(jsonPath("$.creditLimit", is(300)))
				.andExpect(jsonPath("$.availableCredit", is(200)));
	}

	@Test
	void updateUnknownCounterpartyReturnsNotFound() throws Exception {
		when(repository.findById(99L)).thenReturn(Optional.empty());

		mvc.perform(put("/counterparties/99").contentType(MediaType.APPLICATION_JSON).content("{}"))
				.andExpect(status().isNotFound());
		verify(repository, never()).save(any());
	}

	@Test
	void patchAddWithToggleOffUsesInProcessConfirmationService() throws Exception {
		ReflectionTestUtils.setField(controller, "useConfirmationService", false);
		when(repository.findById(1L)).thenReturn(Optional.of(counterparty));
		when(repository.save(any(Counterparty.class))).thenAnswer(inv -> inv.getArgument(0));

		mvc.perform(patch("/counterparties/1").contentType(MediaType.APPLICATION_JSON)
				.content("{\"amount\":\"500.00\",\"operation\":\"ADD\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.availableCredit", is(1000500.00)));

		final ArgumentCaptor<TradeConfirmationDto> sent = ArgumentCaptor.forClass(TradeConfirmationDto.class);
		verify(tradeConfirmationService).sendTradeConfirmation(sent.capture());
		assertEquals("Acme Asset Management", sent.getValue().getCounterpartyName());
		assertEquals(new BigDecimal("500.00"), sent.getValue().getCreditAmount());
		verifyNoInteractions(confirmationMsClient);
	}

	@Test
	void patchAddWithToggleOnUsesConfirmationMicroservice() throws Exception {
		ReflectionTestUtils.setField(controller, "useConfirmationService", true);
		when(repository.findById(1L)).thenReturn(Optional.of(counterparty));
		when(repository.save(any(Counterparty.class))).thenAnswer(inv -> inv.getArgument(0));

		mvc.perform(patch("/counterparties/1").contentType(MediaType.APPLICATION_JSON)
				.content("{\"amount\":\"500.00\",\"operation\":\"ADD\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.availableCredit", is(1000500.00)));

		final ArgumentCaptor<TradeConfirmationDto> sent = ArgumentCaptor.forClass(TradeConfirmationDto.class);
		verify(confirmationMsClient).sendConfirmation(sent.capture());
		assertEquals("Acme Asset Management", sent.getValue().getCounterpartyName());
		assertEquals(new BigDecimal("500.00"), sent.getValue().getCreditAmount());
		verifyNoInteractions(tradeConfirmationService);
	}

	@Test
	void patchDeductDecreasesCreditWithoutConfirmation() throws Exception {
		when(repository.findById(1L)).thenReturn(Optional.of(counterparty));
		when(repository.save(any(Counterparty.class))).thenAnswer(inv -> inv.getArgument(0));

		mvc.perform(patch("/counterparties/1").contentType(MediaType.APPLICATION_JSON)
				.content("{\"amount\":\"300000.00\",\"operation\":\"DEDUCT\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.availableCredit", is(700000.00)));
		verifyNoInteractions(tradeConfirmationService, confirmationMsClient);
	}

	@Test
	void patchDeductAboveAvailableReturnsBadRequest() throws Exception {
		when(repository.findById(1L)).thenReturn(Optional.of(counterparty));

		mvc.perform(patch("/counterparties/1").contentType(MediaType.APPLICATION_JSON)
				.content("{\"amount\":\"1000000.01\",\"operation\":\"DEDUCT\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(status().reason("Insufficient credit"));
		verify(repository, never()).save(any());
	}

	@Test
	void patchUnknownOperationReturnsBadRequest() throws Exception {
		when(repository.findById(1L)).thenReturn(Optional.of(counterparty));

		mvc.perform(patch("/counterparties/1").contentType(MediaType.APPLICATION_JSON)
				.content("{\"amount\":\"10\",\"operation\":\"MULTIPLY\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(content().string("wrong operation"));
		verify(repository, never()).save(any());
		verifyNoInteractions(tradeConfirmationService, confirmationMsClient);
	}

	@Test
	void patchUnknownCounterpartyReturnsNotFound() throws Exception {
		when(repository.findById(99L)).thenReturn(Optional.empty());

		mvc.perform(patch("/counterparties/99").contentType(MediaType.APPLICATION_JSON)
				.content("{\"amount\":\"10\",\"operation\":\"ADD\"}"))
				.andExpect(status().isNotFound());
	}

	@Test
	void deleteCounterpartyDelegatesToRepository() throws Exception {
		mvc.perform(delete("/counterparties/1")).andExpect(status().isOk());
		verify(repository).deleteById(1L);
	}
}
