package com.javieraviles.splitthemonolith.controller;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collections;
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

import com.javieraviles.splitthemonolith.dto.RfqDto;
import com.javieraviles.splitthemonolith.entity.Bond;
import com.javieraviles.splitthemonolith.entity.Counterparty;
import com.javieraviles.splitthemonolith.entity.Rfq;
import com.javieraviles.splitthemonolith.entity.RfqStatus;
import com.javieraviles.splitthemonolith.entity.Side;
import com.javieraviles.splitthemonolith.exception.InsufficientCreditException;
import com.javieraviles.splitthemonolith.repository.RfqRepository;
import com.javieraviles.splitthemonolith.saga.RFQExecutionSaga;

@ExtendWith(MockitoExtension.class)
class RfqControllerTest {

	@Mock
	private RfqRepository repository;

	@Mock
	private RFQExecutionSaga rfqExecutionSaga;

	@InjectMocks
	private RfqController controller;

	private MockMvc mvc;
	private Rfq rfq;

	@BeforeEach
	void setUp() {
		mvc = MockMvcBuilders.standaloneSetup(controller).build();

		final Counterparty counterparty = new Counterparty("Acme Asset Management", "549300EXAMPLE12345678",
				new BigDecimal("50000000.00"));
		ReflectionTestUtils.setField(counterparty, "id", 7L);
		final Bond bond = new Bond("US912828YK15", "US Treasury", new BigDecimal("2.7500"),
				LocalDate.of(2030, 11, 15), new BigDecimal("100000000.00"));
		ReflectionTestUtils.setField(bond, "id", 9L);

		rfq = new Rfq(counterparty, bond, new BigDecimal("5000000.00"), Side.SELL, RfqStatus.EXECUTED,
				new BigDecimal("4987500.00"));
		ReflectionTestUtils.setField(rfq, "id", 3L);
	}

	@Test
	void getAll_mapsEntitiesToDtosWithIds() throws Exception {
		when(repository.findAll()).thenReturn(Collections.singletonList(rfq));

		mvc.perform(get("/rfqs"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$", hasSize(1)))
				.andExpect(jsonPath("$[0].id", is(3)))
				.andExpect(jsonPath("$[0].counterpartyId", is(7)))
				.andExpect(jsonPath("$[0].bondId", is(9)))
				.andExpect(jsonPath("$[0].notionalAmount", is(5000000.00)))
				.andExpect(jsonPath("$[0].side", is("SELL")))
				.andExpect(jsonPath("$[0].status", is("EXECUTED")))
				.andExpect(jsonPath("$[0].executionPrice", is(4987500.00)));
	}

	@Test
	void getOne_withUnknownId_returnsNotFound() throws Exception {
		when(repository.findById(42L)).thenReturn(Optional.empty());

		mvc.perform(get("/rfqs/{id}", 42L)).andExpect(status().isNotFound());
	}

	@Test
	void create_delegatesToSagaAndReturnsCreated() throws Exception {
		when(rfqExecutionSaga.executeRfq(any(RfqDto.class))).thenReturn(rfq);

		mvc.perform(post("/rfqs").contentType(MediaType.APPLICATION_JSON)
				.content("{\"counterpartyId\":7,\"bondId\":9,\"notionalAmount\":5000000.00,"
						+ "\"side\":\"SELL\",\"executionPrice\":4987500.00}"))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.id", is(3)))
				.andExpect(jsonPath("$.status", is("EXECUTED")));

		final ArgumentCaptor<RfqDto> request = ArgumentCaptor.forClass(RfqDto.class);
		verify(rfqExecutionSaga).executeRfq(request.capture());
		assertEquals(7L, request.getValue().getCounterpartyId());
		assertEquals(9L, request.getValue().getBondId());
		assertEquals(new BigDecimal("5000000.00"), request.getValue().getNotionalAmount());
		assertEquals(Side.SELL, request.getValue().getSide());
		assertEquals(new BigDecimal("4987500.00"), request.getValue().getExecutionPrice());
	}

	@Test
	void create_whenSagaRejectsForCredit_returnsBadRequest() throws Exception {
		when(rfqExecutionSaga.executeRfq(any(RfqDto.class))).thenThrow(new InsufficientCreditException());

		mvc.perform(post("/rfqs").contentType(MediaType.APPLICATION_JSON)
				.content("{\"counterpartyId\":7,\"bondId\":9,\"notionalAmount\":5000000.00,"
						+ "\"side\":\"BUY\",\"executionPrice\":4987500.00}"))
				.andExpect(status().isBadRequest())
				.andExpect(status().reason("Insufficient credit"));
	}
}
