package com.javieraviles.splitthemonolith.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.javieraviles.splitthemonolith.exception.InsufficientCreditException;

class CounterpartyTest {

	private Counterparty counterparty;

	@BeforeEach
	void setUp() {
		counterparty = new Counterparty("Acme Asset Management", "549300EXAMPLE12345678",
				new BigDecimal("5000000.00"));
	}

	@Test
	void constructor_setsAvailableCreditToCreditLimit() {
		assertEquals(new BigDecimal("5000000.00"), counterparty.getCreditLimit());
		assertEquals(new BigDecimal("5000000.00"), counterparty.getAvailableCredit());
	}

	@Test
	void addCredit_increasesAvailableCredit() {
		counterparty.addCredit(new BigDecimal("1000000.00"));

		assertEquals(new BigDecimal("6000000.00"), counterparty.getAvailableCredit());
	}

	@Test
	void deductCredit_decreasesAvailableCredit() {
		counterparty.deductCredit(new BigDecimal("1500000.00"));

		assertEquals(new BigDecimal("3500000.00"), counterparty.getAvailableCredit());
	}

	@Test
	void deductCredit_ofFullAmount_leavesZero() {
		counterparty.deductCredit(new BigDecimal("5000000.00"));

		assertEquals(0, BigDecimal.ZERO.compareTo(counterparty.getAvailableCredit()));
	}

	@Test
	void deductCredit_exceedingAvailable_throwsAndLeavesCreditUnchanged() {
		assertThrows(InsufficientCreditException.class,
				() -> counterparty.deductCredit(new BigDecimal("5000000.01")));

		assertEquals(new BigDecimal("5000000.00"), counterparty.getAvailableCredit());
	}

	@Test
	void prePersist_withoutAvailableCredit_defaultsToCreditLimit() {
		final Counterparty fromJson = new Counterparty();
		fromJson.setCreditLimit(new BigDecimal("750000.00"));

		ReflectionTestUtils.invokeMethod(fromJson, "initAvailableCredit");

		assertEquals(new BigDecimal("750000.00"), fromJson.getAvailableCredit());
	}

	@Test
	void prePersist_withAvailableCredit_keepsExistingValue() {
		final Counterparty fromJson = new Counterparty();
		fromJson.setCreditLimit(new BigDecimal("750000.00"));
		fromJson.setAvailableCredit(new BigDecimal("100000.00"));

		ReflectionTestUtils.invokeMethod(fromJson, "initAvailableCredit");

		assertEquals(new BigDecimal("100000.00"), fromJson.getAvailableCredit());
	}

	@Test
	void prePersist_withoutCreditLimit_leavesAvailableCreditNull() {
		final Counterparty fromJson = new Counterparty();

		ReflectionTestUtils.invokeMethod(fromJson, "initAvailableCredit");

		assertNull(fromJson.getAvailableCredit());
	}
}
