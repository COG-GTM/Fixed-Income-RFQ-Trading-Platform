package com.javieraviles.splitthemonolith.saga;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import com.javieraviles.splitthemonolith.dto.RfqDto;
import com.javieraviles.splitthemonolith.entity.Bond;
import com.javieraviles.splitthemonolith.entity.Counterparty;
import com.javieraviles.splitthemonolith.entity.Rfq;
import com.javieraviles.splitthemonolith.entity.RfqStatus;
import com.javieraviles.splitthemonolith.entity.Side;
import com.javieraviles.splitthemonolith.exception.InsufficientNotionalException;
import com.javieraviles.splitthemonolith.exception.ResourceNotFoundException;
import com.javieraviles.splitthemonolith.repository.BondRepository;
import com.javieraviles.splitthemonolith.repository.CounterpartyRepository;
import com.javieraviles.splitthemonolith.repository.RfqRepository;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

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

	private RfqDto newDto() {
		final RfqDto dto = new RfqDto();
		dto.setCounterpartyId(1L);
		dto.setBondId(2L);
		dto.setNotionalAmount(new BigDecimal("100.00"));
		dto.setSide(Side.BUY);
		dto.setExecutionPrice(new BigDecimal("99.00"));
		return dto;
	}

	@Test
	void executeRfqDeductsNotionalAndCreditThenPersistsExecutedRfq() {
		final Bond bond = new Bond("US912828YK15", "US Treasury", new BigDecimal("2.8750"),
				LocalDate.of(2030, 11, 15), new BigDecimal("500.00"));
		final Counterparty cp = new Counterparty("Acme", "549300LEI", new BigDecimal("200.00"));
		when(bondRepository.findById(2L)).thenReturn(Optional.of(bond));
		when(counterpartyRepository.findById(1L)).thenReturn(Optional.of(cp));
		when(rfqRepository.save(any(Rfq.class))).thenAnswer(i -> i.getArgument(0));

		final Rfq saved = saga.executeRfq(newDto());

		assertEquals(new BigDecimal("400.00"), bond.getAvailableNotional());
		assertEquals(new BigDecimal("101.00"), cp.getAvailableCredit());
		assertEquals(RfqStatus.EXECUTED, saved.getStatus());
		assertEquals(Side.BUY, saved.getSide());

		final ArgumentCaptor<Rfq> captor = ArgumentCaptor.forClass(Rfq.class);
		verify(rfqRepository).save(captor.capture());
		assertEquals(cp, captor.getValue().getCounterparty());
		assertEquals(bond, captor.getValue().getBond());
	}

	@Test
	void executeRfqThrowsWhenBondNotFound() {
		when(bondRepository.findById(2L)).thenReturn(Optional.empty());

		assertThrows(ResourceNotFoundException.class, () -> saga.executeRfq(newDto()));
		verify(rfqRepository, never()).save(any());
	}

	@Test
	void executeRfqThrowsWhenCounterpartyNotFound() {
		final Bond bond = new Bond("US912828YK15", "US Treasury", new BigDecimal("2.8750"),
				LocalDate.of(2030, 11, 15), new BigDecimal("500.00"));
		when(bondRepository.findById(2L)).thenReturn(Optional.of(bond));
		when(counterpartyRepository.findById(1L)).thenReturn(Optional.empty());

		assertThrows(ResourceNotFoundException.class, () -> saga.executeRfq(newDto()));
		verify(rfqRepository, never()).save(any());
	}

	@Test
	void executeRfqThrowsWhenInsufficientNotionalAndNothingIsSaved() {
		final Bond bond = new Bond("US912828YK15", "US Treasury", new BigDecimal("2.8750"),
				LocalDate.of(2030, 11, 15), new BigDecimal("50.00"));
		final Counterparty cp = new Counterparty("Acme", "549300LEI", new BigDecimal("200.00"));
		when(bondRepository.findById(2L)).thenReturn(Optional.of(bond));
		when(counterpartyRepository.findById(1L)).thenReturn(Optional.of(cp));

		assertThrows(InsufficientNotionalException.class, () -> saga.executeRfq(newDto()));
		assertEquals(new BigDecimal("200.00"), cp.getAvailableCredit());
		verify(rfqRepository, never()).save(any());
	}
}
