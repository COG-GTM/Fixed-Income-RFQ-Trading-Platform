package com.javieraviles.splitthemonolith.dto;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;

import javax.validation.Validation;
import javax.validation.Validator;

import org.junit.jupiter.api.Test;

import com.javieraviles.splitthemonolith.entity.Side;

// Covers the bean-validation contract declared on RfqDto (@Positive notional/execution price, @NotNull side).
class RfqDtoTest {

	private static final Validator VALIDATOR = Validation.buildDefaultValidatorFactory().getValidator();

	private static RfqDto validRfq() {
		final RfqDto rfq = new RfqDto();
		rfq.setCounterpartyId(1L);
		rfq.setBondId(2L);
		rfq.setNotionalAmount(new BigDecimal("1000000.00"));
		rfq.setSide(Side.BUY);
		rfq.setExecutionPrice(new BigDecimal("998750.00"));
		return rfq;
	}

	@Test
	void wellFormedRfq_hasNoViolations() {
		assertThat(VALIDATOR.validate(validRfq())).isEmpty();
	}

	@Test
	void zeroOrNegativeNotional_isRejected() {
		final RfqDto zero = validRfq();
		zero.setNotionalAmount(BigDecimal.ZERO);
		final RfqDto negative = validRfq();
		negative.setNotionalAmount(new BigDecimal("-1.00"));

		assertThat(VALIDATOR.validate(zero)).extracting(v -> v.getPropertyPath().toString())
				.containsExactly("notionalAmount");
		assertThat(VALIDATOR.validate(negative)).extracting(v -> v.getPropertyPath().toString())
				.containsExactly("notionalAmount");
	}

	@Test
	void negativeExecutionPrice_isRejected() {
		final RfqDto rfq = validRfq();
		rfq.setExecutionPrice(new BigDecimal("-998750.00"));

		assertThat(VALIDATOR.validate(rfq)).extracting(v -> v.getPropertyPath().toString())
				.containsExactly("executionPrice");
	}

	@Test
	void missingSide_isRejected() {
		final RfqDto rfq = validRfq();
		rfq.setSide(null);

		assertThat(VALIDATOR.validate(rfq)).extracting(v -> v.getPropertyPath().toString())
				.containsExactly("side");
	}
}
