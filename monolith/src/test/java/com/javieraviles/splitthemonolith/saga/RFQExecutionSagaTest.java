package com.javieraviles.splitthemonolith.saga;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.javieraviles.splitthemonolith.dto.RfqDto;
import com.javieraviles.splitthemonolith.entity.Bond;
import com.javieraviles.splitthemonolith.entity.Counterparty;
import com.javieraviles.splitthemonolith.entity.Rfq;
import com.javieraviles.splitthemonolith.entity.RfqStatus;
import com.javieraviles.splitthemonolith.entity.Side;
import com.javieraviles.splitthemonolith.exception.InsufficientCreditException;
import com.javieraviles.splitthemonolith.exception.InsufficientNotionalException;
import com.javieraviles.splitthemonolith.exception.ResourceNotFoundException;
import com.javieraviles.splitthemonolith.repository.BondRepository;
import com.javieraviles.splitthemonolith.repository.CounterpartyRepository;
import com.javieraviles.splitthemonolith.repository.RfqRepository;

@ExtendWith(MockitoExtension.class)
class RFQExecutionSagaTest {

	@Mock
	private RfqRepository rfqRepository;

	@Mock
	private CounterpartyRepository counterpartyRepository;

	@Mock
	private BondRepository bondRepository;

	@InjectMocks
	private RFQExecutionSaga saga;

	private Counterparty counterparty;
	private Bond bond;
	private RfqDto request;

	@BeforeEach
	void setUp() {
		counterparty = new Counterparty("Acme Asset Management", "549300EXAMPLE12345678",
				new BigDecimal("1000000.00"));
		bond = new Bond("US912828YK15", "US Treasury", new BigDecimal("2.7500"),
				LocalDate.of(2030, 11, 15), new BigDecimal("2000000.00"));
		request = new RfqDto();
		request.setCounterpartyId(1L);
		request.setBondId(2L);
		request.setNotionalAmount(new BigDecimal("500000.00"));
		request.setSide(Side.BUY);
		request.setExecutionPrice(new BigDecimal("499000.00"));
	}

	@Test
	void executeRfqDeductsNotionalAndCreditAndSavesExecutedRfq() {
		when(bondRepository.findById(2L)).thenReturn(Optional.of(bond));
		when(counterpartyRepository.findById(1L)).thenReturn(Optional.of(counterparty));
		when(rfqRepository.save(any(Rfq.class))).thenAnswer(inv -> inv.getArgument(0));

		final Rfq result = saga.executeRfq(request);

		assertEquals(new BigDecimal("1500000.00"), bond.getAvailableNotional());
		assertEquals(new BigDecimal("501000.00"), counterparty.getAvailableCredit());

		final ArgumentCaptor<Rfq> saved = ArgumentCaptor.forClass(Rfq.class);
		verify(rfqRepository).save(saved.capture());
		assertSame(saved.getValue(), result);
		assertSame(counterparty, result.getCounterparty());
		assertSame(bond, result.getBond());
		assertEquals(new BigDecimal("500000.00"), result.getNotionalAmount());
		assertEquals(Side.BUY, result.getSide());
		assertEquals(RfqStatus.EXECUTED, result.getStatus());
		assertEquals(new BigDecimal("499000.00"), result.getExecutionPrice());
	}

	@Test
	void executeRfqWithUnknownBondThrowsNotFound() {
		when(bondRepository.findById(2L)).thenReturn(Optional.empty());

		assertThrows(ResourceNotFoundException.class, () -> saga.executeRfq(request));
		verify(rfqRepository, never()).save(any());
	}

	@Test
	void executeRfqWithUnknownCounterpartyThrowsNotFoundAndLeavesBondUntouched() {
		when(bondRepository.findById(2L)).thenReturn(Optional.of(bond));
		when(counterpartyRepository.findById(1L)).thenReturn(Optional.empty());

		assertThrows(ResourceNotFoundException.class, () -> saga.executeRfq(request));
		assertEquals(new BigDecimal("2000000.00"), bond.getAvailableNotional());
		verify(rfqRepository, never()).save(any());
	}

	@Test
	void executeRfqWithInsufficientNotionalDoesNotTouchCredit() {
		request.setNotionalAmount(new BigDecimal("2000000.01"));
		when(bondRepository.findById(2L)).thenReturn(Optional.of(bond));
		when(counterpartyRepository.findById(1L)).thenReturn(Optional.of(counterparty));

		assertThrows(InsufficientNotionalException.class, () -> saga.executeRfq(request));
		assertEquals(new BigDecimal("1000000.00"), counterparty.getAvailableCredit());
		verify(rfqRepository, never()).save(any());
	}

	@Test
	void executeRfqWithInsufficientCreditDoesNotSave() {
		request.setExecutionPrice(new BigDecimal("1000000.01"));
		when(bondRepository.findById(2L)).thenReturn(Optional.of(bond));
		when(counterpartyRepository.findById(1L)).thenReturn(Optional.of(counterparty));

		assertThrows(InsufficientCreditException.class, () -> saga.executeRfq(request));
		assertEquals(new BigDecimal("1000000.00"), counterparty.getAvailableCredit());
		verify(rfqRepository, never()).save(any());
	}
}
