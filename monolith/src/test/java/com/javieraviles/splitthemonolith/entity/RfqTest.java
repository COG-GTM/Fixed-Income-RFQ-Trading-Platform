package com.javieraviles.splitthemonolith.entity;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.math.BigDecimal;
import java.time.Instant;

import org.junit.jupiter.api.Test;

class RfqTest {

	@Test
	void onCreate_setsCreatedAtToNow() {
		final Rfq rfq = new Rfq(new Counterparty(), new Bond(), new BigDecimal("1000000.00"),
				Side.BUY, RfqStatus.EXECUTED, new BigDecimal("998750.00"));
		assertNull(rfq.getCreatedAt());

		final Instant before = Instant.now();
		rfq.onCreate();

		assertNotNull(rfq.getCreatedAt());
		assertFalse(rfq.getCreatedAt().isBefore(before));
		assertFalse(rfq.getCreatedAt().isAfter(Instant.now()));
	}
}
