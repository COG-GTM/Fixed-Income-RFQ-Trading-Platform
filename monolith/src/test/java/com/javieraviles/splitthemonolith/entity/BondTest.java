package com.javieraviles.splitthemonolith.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.javieraviles.splitthemonolith.exception.InsufficientNotionalException;

class BondTest {

	private Bond bond;

	@BeforeEach
	void setUp() {
		bond = new Bond("US912828YK15", "US Treasury", new BigDecimal("2.7500"),
				LocalDate.of(2030, 11, 15), new BigDecimal("1000000.00"));
	}

	@Test
	void addNotional_increasesAvailableNotional() {
		bond.addNotional(new BigDecimal("250000.00"));

		assertEquals(new BigDecimal("1250000.00"), bond.getAvailableNotional());
	}

	@Test
	void deductNotional_decreasesAvailableNotional() {
		bond.deductNotional(new BigDecimal("400000.00"));

		assertEquals(new BigDecimal("600000.00"), bond.getAvailableNotional());
	}

	@Test
	void deductNotional_ofFullAmount_leavesZero() {
		bond.deductNotional(new BigDecimal("1000000.00"));

		assertEquals(0, BigDecimal.ZERO.compareTo(bond.getAvailableNotional()));
	}

	@Test
	void deductNotional_exceedingAvailable_throwsAndLeavesNotionalUnchanged() {
		assertThrows(InsufficientNotionalException.class,
				() -> bond.deductNotional(new BigDecimal("1000000.01")));

		assertEquals(new BigDecimal("1000000.00"), bond.getAvailableNotional());
	}
}
