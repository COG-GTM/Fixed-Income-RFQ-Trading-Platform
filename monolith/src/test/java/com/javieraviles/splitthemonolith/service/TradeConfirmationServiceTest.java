package com.javieraviles.splitthemonolith.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

import java.math.BigDecimal;

import com.javieraviles.splitthemonolith.dto.TradeConfirmationDto;

import org.junit.jupiter.api.Test;

class TradeConfirmationServiceTest {

	@Test
	void sendTradeConfirmationLogsWithoutError() {
		final TradeConfirmationService service = new TradeConfirmationService();
		assertDoesNotThrow(() -> service.sendTradeConfirmation(
				new TradeConfirmationDto("Acme", new BigDecimal("100.00"))));
	}
}
