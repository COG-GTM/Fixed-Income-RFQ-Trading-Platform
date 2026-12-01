package com.javieraviles.splitthemonolith.restclient;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;

import java.math.BigDecimal;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.client.RestTemplate;

import com.javieraviles.splitthemonolith.dto.TradeConfirmationDto;

@ExtendWith(MockitoExtension.class)
class TradeConfirmationMicroserviceClientTest {

	@Mock
	private RestTemplate restTemplate;

	@InjectMocks
	private TradeConfirmationMicroserviceClient client;

	@BeforeEach
	void setUp() {
		ReflectionTestUtils.setField(client, "confirmationMsBaseUri", "http://confirmations.test/");
	}

	@Test
	@SuppressWarnings("unchecked")
	void sendConfirmation_postsJsonToConfirmationsEndpoint() {
		final TradeConfirmationDto confirmation = new TradeConfirmationDto("Acme Asset Management",
				new BigDecimal("250000.00"));

		client.sendConfirmation(confirmation);

		final ArgumentCaptor<HttpEntity<TradeConfirmationDto>> entity = ArgumentCaptor.forClass(HttpEntity.class);
		verify(restTemplate).exchange(eq("http://confirmations.test/confirmations/"), eq(HttpMethod.POST),
				entity.capture(), eq(String.class));
		assertSame(confirmation, entity.getValue().getBody());
		assertEquals(MediaType.APPLICATION_JSON, entity.getValue().getHeaders().getContentType());
	}
}
