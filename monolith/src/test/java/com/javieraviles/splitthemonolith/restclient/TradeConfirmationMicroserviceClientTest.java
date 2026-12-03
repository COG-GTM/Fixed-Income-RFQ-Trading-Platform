package com.javieraviles.splitthemonolith.restclient;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;

import java.math.BigDecimal;

import com.javieraviles.splitthemonolith.dto.TradeConfirmationDto;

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

@ExtendWith(MockitoExtension.class)
class TradeConfirmationMicroserviceClientTest {

	@Mock
	private RestTemplate restTemplate;

	@InjectMocks
	private TradeConfirmationMicroserviceClient client;

	@Test
	@SuppressWarnings("unchecked")
	void sendConfirmationPostsJsonToConfirmationsEndpoint() {
		ReflectionTestUtils.setField(client, "confirmationMsBaseUri", "http://localhost:8090/");
		final TradeConfirmationDto confirmation = new TradeConfirmationDto("Acme", new BigDecimal("10.00"));

		client.sendConfirmation(confirmation);

		final ArgumentCaptor<HttpEntity<TradeConfirmationDto>> captor =
				ArgumentCaptor.forClass(HttpEntity.class);
		verify(restTemplate).exchange(eq("http://localhost:8090/confirmations/"), eq(HttpMethod.POST),
				captor.capture(), eq(String.class));
		assertEquals(MediaType.APPLICATION_JSON,
				captor.getValue().getHeaders().getContentType());
		assertEquals(confirmation, captor.getValue().getBody());
	}
}
