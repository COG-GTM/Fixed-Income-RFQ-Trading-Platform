package com.javieraviles.splitthemonolith.saga;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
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

	private static final long BOND_ID = 10L;
	private static final long COUNTERPARTY_ID = 20L;

	@Mock
	private RfqRepository rfqRepository;

	@Mock
	private CounterpartyRepository counterpartyRepository;

	@Mock
	private BondRepository bondRepository;

	@InjectMocks
	private RFQExecutionSaga saga;

	private Bond bond;
	private Counterparty counterparty;

	@BeforeEach
	void setUp() {
		bond = new Bond("US912828ZT09", "US Treasury", new BigDecimal("3.1250"),
				LocalDate.of(2032, 5, 15), new BigDecimal("5000000.00"));
		counterparty = new Counterparty("Fidelity Investments", "549300FIDELITY00001",
				new BigDecimal("2000000.00"));
	}

	@Test
	void executeRfq_deductsNotionalAndCreditAndSavesExecutedRfq() {
		when(bondRepository.findById(BOND_ID)).thenReturn(Optional.of(bond));
		when(counterpartyRepository.findById(COUNTERPARTY_ID)).thenReturn(Optional.of(counterparty));
		when(rfqRepository.save(any(Rfq.class))).thenAnswer(invocation -> invocation.getArgument(0));

		final Rfq result = saga.executeRfq(rfq("1000000.00", "998750.00"));

		assertEquals(new BigDecimal("4000000.00"), bond.getAvailableNotional());
		assertEquals(new BigDecimal("1001250.00"), counterparty.getAvailableCredit());
		assertSame(bond, result.getBond());
		assertSame(counterparty, result.getCounterparty());
		assertEquals(new BigDecimal("1000000.00"), result.getNotionalAmount());
		assertEquals(new BigDecimal("998750.00"), result.getExecutionPrice());
		assertEquals(Side.BUY, result.getSide());
		assertEquals(RfqStatus.EXECUTED, result.getStatus());
	}

	@Test
	void executeRfq_withUnknownBond_throwsNotFoundWithoutTouchingCounterparty() {
		when(bondRepository.findById(BOND_ID)).thenReturn(Optional.empty());

		assertThrows(ResourceNotFoundException.class, () -> saga.executeRfq(rfq("1000000.00", "998750.00")));

		verifyNoInteractions(counterpartyRepository, rfqRepository);
	}

	@Test
	void executeRfq_withUnknownCounterparty_throwsNotFoundAndLeavesBondUnchanged() {
		when(bondRepository.findById(BOND_ID)).thenReturn(Optional.of(bond));
		when(counterpartyRepository.findById(COUNTERPARTY_ID)).thenReturn(Optional.empty());

		assertThrows(ResourceNotFoundException.class, () -> saga.executeRfq(rfq("1000000.00", "998750.00")));

		assertEquals(new BigDecimal("5000000.00"), bond.getAvailableNotional());
		verifyNoInteractions(rfqRepository);
	}

	@Test
	void executeRfq_withInsufficientNotional_throwsBeforeDeductingCredit() {
		when(bondRepository.findById(BOND_ID)).thenReturn(Optional.of(bond));
		when(counterpartyRepository.findById(COUNTERPARTY_ID)).thenReturn(Optional.of(counterparty));

		assertThrows(InsufficientNotionalException.class,
				() -> saga.executeRfq(rfq("6000000.00", "1000000.00")));

		assertEquals(new BigDecimal("2000000.00"), counterparty.getAvailableCredit());
		verify(rfqRepository, never()).save(any());
	}

	@Test
	void executeRfq_withInsufficientCredit_throwsWithoutSavingRfq() {
		when(bondRepository.findById(BOND_ID)).thenReturn(Optional.of(bond));
		when(counterpartyRepository.findById(COUNTERPARTY_ID)).thenReturn(Optional.of(counterparty));

		assertThrows(InsufficientCreditException.class,
				() -> saga.executeRfq(rfq("3000000.00", "2996250.00")));

		assertEquals(new BigDecimal("2000000.00"), counterparty.getAvailableCredit());
		verify(rfqRepository, never()).save(any());
	}

	private static RfqDto rfq(final String notional, final String price) {
		final RfqDto dto = new RfqDto();
		dto.setBondId(BOND_ID);
		dto.setCounterpartyId(COUNTERPARTY_ID);
		dto.setNotionalAmount(new BigDecimal(notional));
		dto.setExecutionPrice(new BigDecimal(price));
		dto.setSide(Side.BUY);
		return dto;
	}
}
