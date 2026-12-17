package com.javieraviles.splitthemonolith.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import com.javieraviles.splitthemonolith.dto.TradeConfirmationDto;

// Covers TradeConfirmationService (README: "A trade confirmation is sent to a counterparty whenever credit is added").
@ExtendWith(OutputCaptureExtension.class)
class TradeConfirmationServiceTest {

	@Test
	void sendTradeConfirmation_logsCounterpartyAndCreditAmount(final CapturedOutput output) {
		new TradeConfirmationService()
				.sendTradeConfirmation(new TradeConfirmationDto("Northwind Pension Fund", new BigDecimal("250000.00")));

		assertThat(output.getOut())
				.contains("Trade confirmation: counterparty Northwind Pension Fund credit updated, amount 250000.00");
	}
}
