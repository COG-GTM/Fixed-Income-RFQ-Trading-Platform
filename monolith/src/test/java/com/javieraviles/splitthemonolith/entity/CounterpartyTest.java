package com.javieraviles.splitthemonolith.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.javieraviles.splitthemonolith.exception.InsufficientCreditException;

class CounterpartyTest {

	private Counterparty counterparty;

	@BeforeEach
	void setUp() {
		counterparty = new Counterparty("Acme Asset Management", "549300EXAMPLE12345678",
				new BigDecimal("1000000.00"));
	}

	@Test
	void constructorInitialisesAvailableCreditToCreditLimit() {
		assertEquals("Acme Asset Management", counterparty.getName());
		assertEquals("549300EXAMPLE12345678", counterparty.getLei());
		assertEquals(new BigDecimal("1000000.00"), counterparty.getCreditLimit());
		assertEquals(new BigDecimal("1000000.00"), counterparty.getAvailableCredit());
	}

	@Test
	void addCreditIncreasesAvailableCredit() {
		counterparty.addCredit(new BigDecimal("500.50"));
		assertEquals(new BigDecimal("1000500.50"), counterparty.getAvailableCredit());
	}

	@Test
	void deductCreditDecreasesAvailableCredit() {
		counterparty.deductCredit(new BigDecimal("300000.00"));
		assertEquals(new BigDecimal("700000.00"), counterparty.getAvailableCredit());
	}

	@Test
	void deductCreditAllowsExactAvailableAmount() {
		counterparty.deductCredit(new BigDecimal("1000000.00"));
		assertEquals(0, BigDecimal.ZERO.compareTo(counterparty.getAvailableCredit()));
	}

	@Test
	void deductCreditAboveAvailableThrowsAndLeavesBalanceUnchanged() {
		assertThrows(InsufficientCreditException.class,
				() -> counterparty.deductCredit(new BigDecimal("1000000.01")));
		assertEquals(new BigDecimal("1000000.00"), counterparty.getAvailableCredit());
	}

	@Test
	void creditLimitIsNotChangedByCreditMovements() {
		counterparty.deductCredit(new BigDecimal("100.00"));
		counterparty.addCredit(new BigDecimal("50.00"));
		assertEquals(new BigDecimal("1000000.00"), counterparty.getCreditLimit());
	}

	@Test
	void settersUpdateFields() {
		counterparty.setName("Other Fund");
		counterparty.setLei("549300OTHER000000001");
		counterparty.setCreditLimit(new BigDecimal("10.00"));
		counterparty.setAvailableCredit(new BigDecimal("5.00"));

		assertEquals("Other Fund", counterparty.getName());
		assertEquals("549300OTHER000000001", counterparty.getLei());
		assertEquals(new BigDecimal("10.00"), counterparty.getCreditLimit());
		assertEquals(new BigDecimal("5.00"), counterparty.getAvailableCredit());
	}
}
