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
	void constructorSetsFields() {
		assertEquals("US912828YK15", bond.getIsin());
		assertEquals("US Treasury", bond.getIssuer());
		assertEquals(new BigDecimal("2.7500"), bond.getCouponRate());
		assertEquals(LocalDate.of(2030, 11, 15), bond.getMaturityDate());
		assertEquals(new BigDecimal("1000000.00"), bond.getAvailableNotional());
	}

	@Test
	void addNotionalIncreasesAvailableNotional() {
		bond.addNotional(new BigDecimal("250000.00"));
		assertEquals(new BigDecimal("1250000.00"), bond.getAvailableNotional());
	}

	@Test
	void deductNotionalDecreasesAvailableNotional() {
		bond.deductNotional(new BigDecimal("400000.00"));
		assertEquals(new BigDecimal("600000.00"), bond.getAvailableNotional());
	}

	@Test
	void deductNotionalAllowsExactAvailableAmount() {
		bond.deductNotional(new BigDecimal("1000000.00"));
		assertEquals(0, BigDecimal.ZERO.compareTo(bond.getAvailableNotional()));
	}

	@Test
	void deductNotionalAboveAvailableThrowsAndLeavesBalanceUnchanged() {
		assertThrows(InsufficientNotionalException.class,
				() -> bond.deductNotional(new BigDecimal("1000000.01")));
		assertEquals(new BigDecimal("1000000.00"), bond.getAvailableNotional());
	}

	@Test
	void settersUpdateFields() {
		bond.setIsin("US912828ZT09");
		bond.setIssuer("Issuer B");
		bond.setCouponRate(new BigDecimal("3.1250"));
		bond.setMaturityDate(LocalDate.of(2032, 5, 15));
		bond.setAvailableNotional(new BigDecimal("5.00"));

		assertEquals("US912828ZT09", bond.getIsin());
		assertEquals("Issuer B", bond.getIssuer());
		assertEquals(new BigDecimal("3.1250"), bond.getCouponRate());
		assertEquals(LocalDate.of(2032, 5, 15), bond.getMaturityDate());
		assertEquals(new BigDecimal("5.00"), bond.getAvailableNotional());
	}
}
