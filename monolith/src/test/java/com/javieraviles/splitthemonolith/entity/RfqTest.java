package com.javieraviles.splitthemonolith.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;

class RfqTest {

	private final Counterparty counterparty = new Counterparty("Acme Asset Management",
			"549300EXAMPLE12345678", new BigDecimal("1000000.00"));
	private final Bond bond = new Bond("US912828YK15", "US Treasury", new BigDecimal("2.7500"),
			LocalDate.of(2030, 11, 15), new BigDecimal("1000000.00"));

	@Test
	void constructorSetsFieldsAndLeavesCreatedAtUnset() {
		final Rfq rfq = new Rfq(counterparty, bond, new BigDecimal("100.00"), Side.BUY,
				RfqStatus.EXECUTED, new BigDecimal("99.50"));

		assertSame(counterparty, rfq.getCounterparty());
		assertSame(bond, rfq.getBond());
		assertEquals(new BigDecimal("100.00"), rfq.getNotionalAmount());
		assertEquals(Side.BUY, rfq.getSide());
		assertEquals(RfqStatus.EXECUTED, rfq.getStatus());
		assertEquals(new BigDecimal("99.50"), rfq.getExecutionPrice());
		assertNull(rfq.getCreatedAt());
	}

	@Test
	void onCreateStampsCreatedAt() {
		final Rfq rfq = new Rfq();
		final Instant before = Instant.now();

		rfq.onCreate();

		assertNotNull(rfq.getCreatedAt());
		assertTrue(!rfq.getCreatedAt().isBefore(before));
	}

	@Test
	void settersUpdateFields() {
		final Rfq rfq = new Rfq();
		rfq.setCounterparty(counterparty);
		rfq.setBond(bond);
		rfq.setNotionalAmount(new BigDecimal("1.00"));
		rfq.setSide(Side.SELL);
		rfq.setStatus(RfqStatus.REJECTED);
		rfq.setExecutionPrice(new BigDecimal("2.00"));

		assertSame(counterparty, rfq.getCounterparty());
		assertSame(bond, rfq.getBond());
		assertEquals(new BigDecimal("1.00"), rfq.getNotionalAmount());
		assertEquals(Side.SELL, rfq.getSide());
		assertEquals(RfqStatus.REJECTED, rfq.getStatus());
		assertEquals(new BigDecimal("2.00"), rfq.getExecutionPrice());
	}
}
