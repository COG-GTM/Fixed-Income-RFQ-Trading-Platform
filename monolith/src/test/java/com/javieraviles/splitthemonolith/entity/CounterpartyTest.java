package com.javieraviles.splitthemonolith.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;

import com.javieraviles.splitthemonolith.exception.InsufficientCreditException;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class CounterpartyTest {

	@Test
	void constructorInitializesAvailableCreditToLimit() {
		final Counterparty cp = new Counterparty("Acme", "549300LEI", new BigDecimal("1000.00"));
		assertEquals(new BigDecimal("1000.00"), cp.getAvailableCredit());
	}

	@Test
	void addCreditIncreasesAvailableCredit() {
		final Counterparty cp = new Counterparty("Acme", "549300LEI", new BigDecimal("1000.00"));
		cp.addCredit(new BigDecimal("250.00"));
		assertEquals(new BigDecimal("1250.00"), cp.getAvailableCredit());
	}

	@Test
	void deductCreditDecreasesAvailableCredit() {
		final Counterparty cp = new Counterparty("Acme", "549300LEI", new BigDecimal("1000.00"));
		cp.deductCredit(new BigDecimal("400.00"));
		assertEquals(new BigDecimal("600.00"), cp.getAvailableCredit());
	}

	@Test
	void deductCreditAboveBalanceThrows() {
		final Counterparty cp = new Counterparty("Acme", "549300LEI", new BigDecimal("1000.00"));
		assertThrows(InsufficientCreditException.class,
				() -> cp.deductCredit(new BigDecimal("1000.01")));
		assertEquals(new BigDecimal("1000.00"), cp.getAvailableCredit());
	}

	@Test
	void prePersistInitializesAvailableCreditWhenNull() {
		final Counterparty cp = new Counterparty();
		cp.setCreditLimit(new BigDecimal("750.00"));
		ReflectionTestUtils.invokeMethod(cp, "initAvailableCredit");
		assertEquals(new BigDecimal("750.00"), cp.getAvailableCredit());
	}

	@Test
	void prePersistLeavesExplicitAvailableCreditUntouched() {
		final Counterparty cp = new Counterparty();
		cp.setCreditLimit(new BigDecimal("750.00"));
		cp.setAvailableCredit(new BigDecimal("100.00"));
		ReflectionTestUtils.invokeMethod(cp, "initAvailableCredit");
		assertEquals(new BigDecimal("100.00"), cp.getAvailableCredit());
	}

	@Test
	void gettersAndSetters() {
		final Counterparty cp = new Counterparty();
		cp.setName("Fidelity");
		cp.setLei("549300FIDELITY00001");
		cp.setCreditLimit(new BigDecimal("2000.00"));
		cp.setAvailableCredit(new BigDecimal("1500.00"));

		assertEquals("Fidelity", cp.getName());
		assertEquals("549300FIDELITY00001", cp.getLei());
		assertEquals(new BigDecimal("2000.00"), cp.getCreditLimit());
		assertEquals(new BigDecimal("1500.00"), cp.getAvailableCredit());
		assertEquals(0L, cp.getId());
	}

	@Test
	void defaultConstructorLeavesFieldsNull() {
		final Counterparty cp = new Counterparty();
		assertNull(cp.getName());
		assertNull(cp.getAvailableCredit());
	}
}
