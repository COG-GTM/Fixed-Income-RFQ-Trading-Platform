package com.javieraviles.splitthemonolith.controller;

import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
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
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.javieraviles.splitthemonolith.dto.TradeConfirmationDto;
import com.javieraviles.splitthemonolith.entity.Counterparty;
import com.javieraviles.splitthemonolith.repository.CounterpartyRepository;
import com.javieraviles.splitthemonolith.restclient.TradeConfirmationMicroserviceClient;
import com.javieraviles.splitthemonolith.service.TradeConfirmationService;

@ExtendWith(MockitoExtension.class)
class CounterpartyControllerTest {

	private static final long ID = 1L;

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
	void getOne_withUnknownId_returnsNotFound() throws Exception {
		when(repository.findById(ID)).thenReturn(Optional.empty());

		mvc.perform(get("/counterparties/{id}", ID)).andExpect(status().isNotFound());
	}

	@Test
	void update_copiesAllFieldsAndSaves() throws Exception {
		when(repository.findById(ID)).thenReturn(Optional.of(counterparty));
		when(repository.save(any(Counterparty.class))).thenAnswer(invocation -> invocation.getArgument(0));

		mvc.perform(put("/counterparties/{id}", ID).contentType(MediaType.APPLICATION_JSON)
				.content("{\"name\":\"Acme Global\",\"lei\":\"549300UPDATED0000001\","
						+ "\"creditLimit\":2000000.00,\"availableCredit\":1500000.00}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.name", is("Acme Global")))
				.andExpect(jsonPath("$.lei", is("549300UPDATED0000001")))
				.andExpect(jsonPath("$.creditLimit", is(2000000.00)))
				.andExpect(jsonPath("$.availableCredit", is(1500000.00)));

		verify(repository).save(same(counterparty));
	}

	@Test
	void update_withUnknownId_returnsNotFound() throws Exception {
		when(repository.findById(ID)).thenReturn(Optional.empty());

		mvc.perform(put("/counterparties/{id}", ID).contentType(MediaType.APPLICATION_JSON).content("{}"))
				.andExpect(status().isNotFound());
		verify(repository, never()).save(any());
	}

	@Test
	void patchAdd_withConfirmationServiceOff_usesInProcessConfirmation() throws Exception {
		ReflectionTestUtils.setField(controller, "useConfirmationService", false);
		when(repository.findById(ID)).thenReturn(Optional.of(counterparty));
		when(repository.save(any(Counterparty.class))).thenAnswer(invocation -> invocation.getArgument(0));

		patchCredit("ADD", "250000.00")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.availableCredit", is(1250000.00)));

		final ArgumentCaptor<TradeConfirmationDto> confirmation = ArgumentCaptor.forClass(TradeConfirmationDto.class);
		verify(tradeConfirmationService).sendTradeConfirmation(confirmation.capture());
		verifyNoInteractions(confirmationMsClient);
		assertEquals("Acme Asset Management",
				confirmation.getValue().getCounterpartyName());
		assertEquals(new BigDecimal("250000.00"),
				confirmation.getValue().getCreditAmount());
	}

	@Test
	void patchAdd_withConfirmationServiceOn_usesConfirmationMicroservice() throws Exception {
		ReflectionTestUtils.setField(controller, "useConfirmationService", true);
		when(repository.findById(ID)).thenReturn(Optional.of(counterparty));
		when(repository.save(any(Counterparty.class))).thenAnswer(invocation -> invocation.getArgument(0));

		patchCredit("ADD", "250000.00").andExpect(status().isOk());

		verify(confirmationMsClient).sendConfirmation(any(TradeConfirmationDto.class));
		verifyNoInteractions(tradeConfirmationService);
	}

	@Test
	void patchDeduct_reducesCreditWithoutSendingConfirmation() throws Exception {
		when(repository.findById(ID)).thenReturn(Optional.of(counterparty));
		when(repository.save(any(Counterparty.class))).thenAnswer(invocation -> invocation.getArgument(0));

		patchCredit("DEDUCT", "400000.00")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.availableCredit", is(600000.00)));

		verifyNoInteractions(tradeConfirmationService, confirmationMsClient);
	}

	@Test
	void patchDeduct_exceedingAvailableCredit_returnsBadRequest() throws Exception {
		when(repository.findById(ID)).thenReturn(Optional.of(counterparty));

		patchCredit("DEDUCT", "1000000.01")
				.andExpect(status().isBadRequest())
				.andExpect(status().reason("Insufficient credit"));

		verify(repository, never()).save(any());
	}

	@Test
	void patch_withUnknownOperation_returnsBadRequest() throws Exception {
		when(repository.findById(ID)).thenReturn(Optional.of(counterparty));

		patchCredit("MULTIPLY", "100.00")
				.andExpect(status().isBadRequest())
				.andExpect(content().string("wrong operation"));

		verify(repository, never()).save(any());
	}

	@Test
	void patch_withNonNumericAmount_returnsBadRequest() throws Exception {
		when(repository.findById(ID)).thenReturn(Optional.of(counterparty));

		patchCredit("ADD", "lots")
				.andExpect(status().isBadRequest())
				.andExpect(content().string("wrong operation"));

		verifyNoInteractions(tradeConfirmationService, confirmationMsClient);
	}

	@Test
	void patch_withUnknownId_returnsNotFound() throws Exception {
		when(repository.findById(ID)).thenReturn(Optional.empty());

		patchCredit("ADD", "100.00").andExpect(status().isNotFound());
	}

	private ResultActions patchCredit(final String operation,
			final String amount) throws Exception {
		return mvc.perform(patch("/counterparties/{id}", ID).contentType(MediaType.APPLICATION_JSON)
				.content("{\"operation\":\"" + operation + "\",\"amount\":\"" + amount + "\"}"));
	}
}
