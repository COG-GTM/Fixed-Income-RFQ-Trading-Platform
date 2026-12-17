package com.javieraviles.splitthemonolith.controller;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;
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

import com.javieraviles.splitthemonolith.dto.RfqDto;
import com.javieraviles.splitthemonolith.entity.Bond;
import com.javieraviles.splitthemonolith.entity.Counterparty;
import com.javieraviles.splitthemonolith.entity.Rfq;
import com.javieraviles.splitthemonolith.entity.RfqStatus;
import com.javieraviles.splitthemonolith.entity.Side;
import com.javieraviles.splitthemonolith.exception.InsufficientCreditException;
import com.javieraviles.splitthemonolith.exception.InsufficientNotionalException;
import com.javieraviles.splitthemonolith.exception.ResourceNotFoundException;
import com.javieraviles.splitthemonolith.repository.RfqRepository;
import com.javieraviles.splitthemonolith.saga.RFQExecutionSaga;

@ExtendWith(MockitoExtension.class)
class RfqControllerTest {

	private static final String RFQ_JSON = "{\"counterpartyId\":3,\"bondId\":5,\"notionalAmount\":1000000,"
			+ "\"side\":\"BUY\",\"executionPrice\":998750}";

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
		ReflectionTestUtils.setField(counterparty, "id", 3L);
		final Bond bond = new Bond("US912828YK15", "US Treasury", new BigDecimal("2.7500"),
				LocalDate.of(2030, 11, 15), new BigDecimal("100000000.00"));
		ReflectionTestUtils.setField(bond, "id", 5L);
		rfq = new Rfq(counterparty, bond, new BigDecimal("1000000.00"), Side.BUY, RfqStatus.EXECUTED,
				new BigDecimal("998750.00"));
		ReflectionTestUtils.setField(rfq, "id", 7L);
	}

	@Test
	void getAllMapsRfqsToDtos() throws Exception {
		when(repository.findAll()).thenReturn(Arrays.asList(rfq));

		mvc.perform(get("/rfqs")).andExpect(status().isOk())
				.andExpect(jsonPath("$", hasSize(1)))
				.andExpect(jsonPath("$[0].id", is(7)))
				.andExpect(jsonPath("$[0].counterpartyId", is(3)))
				.andExpect(jsonPath("$[0].bondId", is(5)))
				.andExpect(jsonPath("$[0].side", is("BUY")))
				.andExpect(jsonPath("$[0].status", is("EXECUTED")));
	}

	@Test
	void getOneReturnsDto() throws Exception {
		when(repository.findById(7L)).thenReturn(Optional.of(rfq));

		mvc.perform(get("/rfqs/7")).andExpect(status().isOk())
				.andExpect(jsonPath("$.id", is(7)))
				.andExpect(jsonPath("$.notionalAmount", is(1000000.00)))
				.andExpect(jsonPath("$.executionPrice", is(998750.00)));
	}

	@Test
	void getOneUnknownReturnsNotFound() throws Exception {
		when(repository.findById(99L)).thenReturn(Optional.empty());

		mvc.perform(get("/rfqs/99")).andExpect(status().isNotFound());
	}

	@Test
	void createRfqExecutesSagaAndReturnsCreated() throws Exception {
		when(rfqExecutionSaga.executeRfq(any(RfqDto.class))).thenReturn(rfq);

		mvc.perform(post("/rfqs").contentType(MediaType.APPLICATION_JSON).content(RFQ_JSON))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.id", is(7)))
				.andExpect(jsonPath("$.status", is("EXECUTED")));

		final ArgumentCaptor<RfqDto> request = ArgumentCaptor.forClass(RfqDto.class);
		verify(rfqExecutionSaga).executeRfq(request.capture());
		assertEquals(3L, request.getValue().getCounterpartyId());
		assertEquals(5L, request.getValue().getBondId());
		assertEquals(0, new BigDecimal("1000000").compareTo(request.getValue().getNotionalAmount()));
		assertEquals(Side.BUY, request.getValue().getSide());
		assertEquals(0, new BigDecimal("998750").compareTo(request.getValue().getExecutionPrice()));
	}

	@Test
	void createRfqWithInsufficientNotionalReturnsBadRequest() throws Exception {
		when(rfqExecutionSaga.executeRfq(any(RfqDto.class))).thenThrow(new InsufficientNotionalException());

		mvc.perform(post("/rfqs").contentType(MediaType.APPLICATION_JSON).content(RFQ_JSON))
				.andExpect(status().isBadRequest())
				.andExpect(status().reason("Insufficient notional"));
	}

	@Test
	void createRfqWithInsufficientCreditReturnsBadRequest() throws Exception {
		when(rfqExecutionSaga.executeRfq(any(RfqDto.class))).thenThrow(new InsufficientCreditException());

		mvc.perform(post("/rfqs").contentType(MediaType.APPLICATION_JSON).content(RFQ_JSON))
				.andExpect(status().isBadRequest())
				.andExpect(status().reason("Insufficient credit"));
	}

	@Test
	void createRfqWithUnknownResourceReturnsNotFound() throws Exception {
		when(rfqExecutionSaga.executeRfq(any(RfqDto.class))).thenThrow(new ResourceNotFoundException());

		mvc.perform(post("/rfqs").contentType(MediaType.APPLICATION_JSON).content(RFQ_JSON))
				.andExpect(status().isNotFound());
	}

	@Test
	void deleteRfqDelegatesToRepository() throws Exception {
		mvc.perform(delete("/rfqs/7")).andExpect(status().isOk());
		verify(repository).deleteById(7L);
	}
}
