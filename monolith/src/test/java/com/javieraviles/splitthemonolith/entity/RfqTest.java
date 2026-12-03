package com.javieraviles.splitthemonolith.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class RfqTest {

	private Rfq newRfq() {
		final Counterparty cp = new Counterparty("Acme", "549300LEI", new BigDecimal("1000.00"));
		final Bond bond = new Bond("US912828YK15", "US Treasury", new BigDecimal("2.8750"),
				LocalDate.of(2030, 11, 15), new BigDecimal("5000.00"));
		return new Rfq(cp, bond, new BigDecimal("100.00"), Side.BUY, RfqStatus.EXECUTED,
				new BigDecimal("99.50"));
	}

	@Test
	void constructorAndGetters() {
		final Rfq rfq = newRfq();
		assertEquals("Acme", rfq.getCounterparty().getName());
		assertEquals("US912828YK15", rfq.getBond().getIsin());
		assertEquals(new BigDecimal("100.00"), rfq.getNotionalAmount());
		assertEquals(Side.BUY, rfq.getSide());
		assertEquals(RfqStatus.EXECUTED, rfq.getStatus());
		assertEquals(new BigDecimal("99.50"), rfq.getExecutionPrice());
		assertNull(rfq.getCreatedAt());
	}

	@Test
	void onCreateSetsCreatedAt() {
		final Rfq rfq = newRfq();
		ReflectionTestUtils.invokeMethod(rfq, "onCreate");
		assertNotNull(rfq.getCreatedAt());
	}

	@Test
	void setters() {
		final Rfq rfq = new Rfq();
		final Counterparty cp = new Counterparty();
		final Bond bond = new Bond();
		rfq.setCounterparty(cp);
		rfq.setBond(bond);
		rfq.setNotionalAmount(new BigDecimal("10.00"));
		rfq.setSide(Side.SELL);
		rfq.setStatus(RfqStatus.REJECTED);
		rfq.setExecutionPrice(new BigDecimal("9.00"));

		assertEquals(cp, rfq.getCounterparty());
		assertEquals(bond, rfq.getBond());
		assertEquals(new BigDecimal("10.00"), rfq.getNotionalAmount());
		assertEquals(Side.SELL, rfq.getSide());
		assertEquals(RfqStatus.REJECTED, rfq.getStatus());
		assertEquals(new BigDecimal("9.00"), rfq.getExecutionPrice());
		assertEquals(0L, rfq.getId());
	}
}
