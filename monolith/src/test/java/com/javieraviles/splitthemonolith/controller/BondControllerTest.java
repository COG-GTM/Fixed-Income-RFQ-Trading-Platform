package com.javieraviles.splitthemonolith.controller;

import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.javieraviles.splitthemonolith.entity.Bond;
import com.javieraviles.splitthemonolith.repository.BondRepository;

@ExtendWith(MockitoExtension.class)
class BondControllerTest {

	private static final long ID = 1L;

	@Mock
	private BondRepository repository;

	@InjectMocks
	private BondController controller;

	private MockMvc mvc;
	private Bond bond;

	@BeforeEach
	void setUp() {
		mvc = MockMvcBuilders.standaloneSetup(controller).build();
		bond = new Bond("US912828YK15", "US Treasury", new BigDecimal("2.7500"),
				LocalDate.of(2030, 11, 15), new BigDecimal("1000000.00"));
	}

	@Test
	void getOne_withUnknownId_returnsNotFound() throws Exception {
		when(repository.findById(ID)).thenReturn(Optional.empty());

		mvc.perform(get("/bonds/{id}", ID)).andExpect(status().isNotFound());
	}

	@Test
	void update_copiesAllFieldsAndSaves() throws Exception {
		when(repository.findById(ID)).thenReturn(Optional.of(bond));
		when(repository.save(any(Bond.class))).thenAnswer(invocation -> invocation.getArgument(0));

		mvc.perform(put("/bonds/{id}", ID).contentType(MediaType.APPLICATION_JSON)
				.content("{\"isin\":\"US912828ZT09\",\"issuer\":\"US Treasury Reopening\",\"couponRate\":3.1250,"
						+ "\"maturityDate\":\"2032-05-15\",\"availableNotional\":2500000.00}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.isin", is("US912828ZT09")))
				.andExpect(jsonPath("$.issuer", is("US Treasury Reopening")))
				.andExpect(jsonPath("$.couponRate", is(3.125)))
				.andExpect(jsonPath("$.availableNotional", is(2500000.00)));

		assertEquals(LocalDate.of(2032, 5, 15), bond.getMaturityDate());
		verify(repository).save(same(bond));
	}

	@Test
	void update_withUnknownId_returnsNotFound() throws Exception {
		when(repository.findById(ID)).thenReturn(Optional.empty());

		mvc.perform(put("/bonds/{id}", ID).contentType(MediaType.APPLICATION_JSON).content("{}"))
				.andExpect(status().isNotFound());
		verify(repository, never()).save(any());
	}

	@Test
	void patchAdd_increasesNotional() throws Exception {
		when(repository.findById(ID)).thenReturn(Optional.of(bond));
		when(repository.save(any(Bond.class))).thenAnswer(invocation -> invocation.getArgument(0));

		patchNotional("ADD", "500000.00")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.availableNotional", is(1500000.00)));
	}

	@Test
	void patchDeduct_decreasesNotional() throws Exception {
		when(repository.findById(ID)).thenReturn(Optional.of(bond));
		when(repository.save(any(Bond.class))).thenAnswer(invocation -> invocation.getArgument(0));

		patchNotional("DEDUCT", "250000.00")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.availableNotional", is(750000.00)));
	}

	@Test
	void patchDeduct_exceedingAvailableNotional_returnsBadRequest() throws Exception {
		when(repository.findById(ID)).thenReturn(Optional.of(bond));

		patchNotional("DEDUCT", "1000000.01")
				.andExpect(status().isBadRequest())
				.andExpect(status().reason("Insufficient notional"));

		verify(repository, never()).save(any());
	}

	@Test
	void patch_withUnknownOperation_returnsBadRequest() throws Exception {
		when(repository.findById(ID)).thenReturn(Optional.of(bond));

		patchNotional("MULTIPLY", "100.00")
				.andExpect(status().isBadRequest())
				.andExpect(content().string("wrong operation"));

		verify(repository, never()).save(any());
	}

	@Test
	void patch_withUnknownId_returnsNotFound() throws Exception {
		when(repository.findById(ID)).thenReturn(Optional.empty());

		patchNotional("ADD", "100.00").andExpect(status().isNotFound());
	}

	private ResultActions patchNotional(final String operation, final String amount) throws Exception {
		return mvc.perform(patch("/bonds/{id}", ID).contentType(MediaType.APPLICATION_JSON)
				.content("{\"operation\":\"" + operation + "\",\"amount\":\"" + amount + "\"}"));
	}
}
