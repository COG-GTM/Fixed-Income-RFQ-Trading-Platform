package com.javieraviles.splitthemonolith.exception;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.servlet.mvc.annotation.ResponseStatusExceptionResolver;

// Covers the HTTP mapping of the domain exceptions (README: insufficient notional/credit -> 400, missing counterparty/bond -> 404).
class ExceptionStatusMappingTest {

	private final ResponseStatusExceptionResolver resolver = new ResponseStatusExceptionResolver();

	private MockHttpServletResponse resolve(final Exception exception) {
		final MockHttpServletResponse response = new MockHttpServletResponse();
		assertThat(resolver.resolveException(new MockHttpServletRequest(), response, null, exception)).isNotNull();
		return response;
	}

	@Test
	void insufficientNotional_mapsToBadRequestWithReason() {
		final MockHttpServletResponse response = resolve(new InsufficientNotionalException());

		assertThat(response.getStatus()).isEqualTo(400);
		assertThat(response.getErrorMessage()).isEqualTo("Insufficient notional");
	}

	@Test
	void insufficientCredit_mapsToBadRequestWithReason() {
		final MockHttpServletResponse response = resolve(new InsufficientCreditException());

		assertThat(response.getStatus()).isEqualTo(400);
		assertThat(response.getErrorMessage()).isEqualTo("Insufficient credit");
	}

	@Test
	void resourceNotFound_mapsToNotFound() {
		final MockHttpServletResponse response = resolve(new ResourceNotFoundException());

		assertThat(response.getStatus()).isEqualTo(404);
	}
}
