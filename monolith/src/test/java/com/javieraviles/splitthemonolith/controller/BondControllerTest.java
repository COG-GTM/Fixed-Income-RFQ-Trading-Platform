package com.javieraviles.splitthemonolith.controller;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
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
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.javieraviles.splitthemonolith.entity.Bond;
import com.javieraviles.splitthemonolith.repository.BondRepository;

@ExtendWith(MockitoExtension.class)
class BondControllerTest {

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
	void getAllReturnsBonds() throws Exception {
		when(repository.findAll()).thenReturn(Arrays.asList(bond));

		mvc.perform(get("/bonds")).andExpect(status().isOk())
				.andExpect(jsonPath("$", hasSize(1)))
				.andExpect(jsonPath("$[0].isin", is("US912828YK15")));
	}

	@Test
	void createBondReturnsCreated() throws Exception {
		when(repository.save(any(Bond.class))).thenAnswer(inv -> inv.getArgument(0));

		mvc.perform(post("/bonds").contentType(MediaType.APPLICATION_JSON)
				.content("{\"isin\":\"US912828ZT09\",\"issuer\":\"US Treasury\",\"couponRate\":3.125,"
						+ "\"maturityDate\":\"2032-05-15\",\"availableNotional\":500}"))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.isin", is("US912828ZT09")))
				.andExpect(jsonPath("$.availableNotional", is(500)));
	}

	@Test
	void getOneReturnsBond() throws Exception {
		when(repository.findById(1L)).thenReturn(Optional.of(bond));

		mvc.perform(get("/bonds/1")).andExpect(status().isOk())
				.andExpect(jsonPath("$.issuer", is("US Treasury")));
	}

	@Test
	void getOneUnknownReturnsNotFound() throws Exception {
		when(repository.findById(99L)).thenReturn(Optional.empty());

		mvc.perform(get("/bonds/99")).andExpect(status().isNotFound());
	}

	@Test
	void updateBondReplacesFields() throws Exception {
		when(repository.findById(1L)).thenReturn(Optional.of(bond));
		when(repository.save(any(Bond.class))).thenAnswer(inv -> inv.getArgument(0));

		mvc.perform(put("/bonds/1").contentType(MediaType.APPLICATION_JSON)
				.content("{\"isin\":\"US912828ZT09\",\"issuer\":\"Issuer B\",\"couponRate\":3.125,"
						+ "\"maturityDate\":\"2032-05-15\",\"availableNotional\":42}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.isin", is("US912828ZT09")))
				.andExpect(jsonPath("$.issuer", is("Issuer B")))
				.andExpect(jsonPath("$.couponRate", is(3.125)))
				.andExpect(jsonPath("$.availableNotional", is(42)));
	}

	@Test
	void updateUnknownBondReturnsNotFound() throws Exception {
		when(repository.findById(99L)).thenReturn(Optional.empty());

		mvc.perform(put("/bonds/99").contentType(MediaType.APPLICATION_JSON).content("{}"))
				.andExpect(status().isNotFound());
		verify(repository, never()).save(any());
	}

	@Test
	void patchAddIncreasesNotional() throws Exception {
		when(repository.findById(1L)).thenReturn(Optional.of(bond));
		when(repository.save(any(Bond.class))).thenAnswer(inv -> inv.getArgument(0));

		mvc.perform(patch("/bonds/1").contentType(MediaType.APPLICATION_JSON)
				.content("{\"amount\":\"250000.00\",\"operation\":\"ADD\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.availableNotional", is(1250000.00)));
	}

	@Test
	void patchDeductDecreasesNotional() throws Exception {
		when(repository.findById(1L)).thenReturn(Optional.of(bond));
		when(repository.save(any(Bond.class))).thenAnswer(inv -> inv.getArgument(0));

		mvc.perform(patch("/bonds/1").contentType(MediaType.APPLICATION_JSON)
				.content("{\"amount\":\"400000.00\",\"operation\":\"DEDUCT\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.availableNotional", is(600000.00)));
	}

	@Test
	void patchDeductAboveAvailableReturnsBadRequest() throws Exception {
		when(repository.findById(1L)).thenReturn(Optional.of(bond));

		mvc.perform(patch("/bonds/1").contentType(MediaType.APPLICATION_JSON)
				.content("{\"amount\":\"1000000.01\",\"operation\":\"DEDUCT\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(status().reason("Insufficient notional"));
		verify(repository, never()).save(any());
	}

	@Test
	void patchUnknownOperationReturnsBadRequest() throws Exception {
		when(repository.findById(1L)).thenReturn(Optional.of(bond));

		mvc.perform(patch("/bonds/1").contentType(MediaType.APPLICATION_JSON)
				.content("{\"amount\":\"10\",\"operation\":\"MULTIPLY\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(content().string("wrong operation"));
		verify(repository, never()).save(any());
	}

	@Test
	void patchNonNumericAmountReturnsBadRequest() throws Exception {
		when(repository.findById(1L)).thenReturn(Optional.of(bond));

		mvc.perform(patch("/bonds/1").contentType(MediaType.APPLICATION_JSON)
				.content("{\"amount\":\"abc\",\"operation\":\"ADD\"}"))
				.andExpect(status().isBadRequest());
		verify(repository, never()).save(any());
	}

	@Test
	void patchUnknownBondReturnsNotFound() throws Exception {
		when(repository.findById(99L)).thenReturn(Optional.empty());

		mvc.perform(patch("/bonds/99").contentType(MediaType.APPLICATION_JSON)
				.content("{\"amount\":\"10\",\"operation\":\"ADD\"}"))
				.andExpect(status().isNotFound());
	}

	@Test
	void deleteBondDelegatesToRepository() throws Exception {
		mvc.perform(delete("/bonds/1")).andExpect(status().isOk());
		verify(repository).deleteById(1L);
	}
}
