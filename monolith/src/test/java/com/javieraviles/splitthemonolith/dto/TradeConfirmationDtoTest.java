package com.javieraviles.splitthemonolith.dto;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;

import javax.validation.Validation;
import javax.validation.Validator;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

// Covers TradeConfirmationDto: the JSON payload sent to ConfirmationMS (counterpartyName, creditAmount) and its @Positive creditAmount rule.
class TradeConfirmationDtoTest {

	private static final ObjectMapper MAPPER = new ObjectMapper();

	private static final Validator VALIDATOR = Validation.buildDefaultValidatorFactory().getValidator();

	@Test
	void serializesToConfirmationPayloadFieldNames() throws Exception {
		final JsonNode json = MAPPER.readTree(MAPPER.writeValueAsString(
				new TradeConfirmationDto("Acme Asset Management", new BigDecimal("250000.00"))));

		assertThat(json.size()).isEqualTo(2);
		assertThat(json.get("counterpartyName").asText()).isEqualTo("Acme Asset Management");
		assertThat(json.get("creditAmount").decimalValue()).isEqualByComparingTo("250000.00");
	}

	@Test
	void deserializesFromConfirmationPayload() throws Exception {
		final TradeConfirmationDto dto = MAPPER.readValue(
				"{\"counterpartyName\":\"Harbor Pension Fund\",\"creditAmount\":1500000.50}", TradeConfirmationDto.class);

		assertThat(dto.getCounterpartyName()).isEqualTo("Harbor Pension Fund");
		assertThat(dto.getCreditAmount()).isEqualByComparingTo("1500000.50");
	}

	@Test
	void positiveCreditAmount_isValid() {
		assertThat(VALIDATOR.validate(new TradeConfirmationDto("Harbor Pension Fund", new BigDecimal("0.01"))))
				.isEmpty();
	}

	@Test
	void zeroOrNegativeCreditAmount_isRejected() {
		assertThat(VALIDATOR.validate(new TradeConfirmationDto("Harbor Pension Fund", BigDecimal.ZERO))).hasSize(1);
		assertThat(VALIDATOR.validate(new TradeConfirmationDto("Harbor Pension Fund", new BigDecimal("-5.00"))))
				.hasSize(1);
	}
}
