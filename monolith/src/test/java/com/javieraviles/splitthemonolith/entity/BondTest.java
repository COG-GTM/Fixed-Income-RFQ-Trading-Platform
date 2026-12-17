package com.javieraviles.splitthemonolith.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.javieraviles.splitthemonolith.exception.InsufficientNotionalException;

import org.junit.jupiter.api.Test;

class BondTest {

	private Bond newBond() {
		return new Bond("US912828YK15", "US Treasury", new BigDecimal("2.8750"),
				LocalDate.of(2030, 11, 15), new BigDecimal("1000.00"));
	}

	@Test
	void addNotionalIncreasesAvailableNotional() {
		final Bond bond = newBond();
		bond.addNotional(new BigDecimal("250.00"));
		assertEquals(new BigDecimal("1250.00"), bond.getAvailableNotional());
	}

	@Test
	void deductNotionalDecreasesAvailableNotional() {
		final Bond bond = newBond();
		bond.deductNotional(new BigDecimal("400.00"));
		assertEquals(new BigDecimal("600.00"), bond.getAvailableNotional());
	}

	@Test
	void deductNotionalAllowsExactBalance() {
		final Bond bond = newBond();
		bond.deductNotional(new BigDecimal("1000.00"));
		assertEquals(new BigDecimal("0.00"), bond.getAvailableNotional());
	}

	@Test
	void deductNotionalAboveBalanceThrows() {
		final Bond bond = newBond();
		assertThrows(InsufficientNotionalException.class,
				() -> bond.deductNotional(new BigDecimal("1000.01")));
		assertEquals(new BigDecimal("1000.00"), bond.getAvailableNotional());
	}

	@Test
	void gettersAndSetters() {
		final Bond bond = new Bond();
		bond.setIsin("US912828EF56");
		bond.setIssuer("Issuer X");
		bond.setCouponRate(new BigDecimal("1.5000"));
		bond.setMaturityDate(LocalDate.of(2031, 1, 1));
		bond.setAvailableNotional(new BigDecimal("5.00"));

		assertEquals("US912828EF56", bond.getIsin());
		assertEquals("Issuer X", bond.getIssuer());
		assertEquals(new BigDecimal("1.5000"), bond.getCouponRate());
		assertEquals(LocalDate.of(2031, 1, 1), bond.getMaturityDate());
		assertEquals(new BigDecimal("5.00"), bond.getAvailableNotional());
		assertEquals(0L, bond.getId());
	}
}
