package com.javieraviles.splitthemonolith.saga;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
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

// Covers RFQExecutionSaga.executeRfq domain rules (README "Domain Entities": notional/credit checks, RFQ EXECUTED) with repositories stubbed.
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
		bond = new Bond("US912828UN88", "US Treasury", new BigDecimal("2.0000"), LocalDate.of(2029, 2, 15),
				new BigDecimal("10000000.00"));
		counterparty = new Counterparty("Unit Test Capital", "549300UNITTEST000001", new BigDecimal("5000000.00"));
	}

	private RfqDto rfq(final String notional, final String price, final Side side) {
		final RfqDto dto = new RfqDto();
		dto.setBondId(BOND_ID);
		dto.setCounterpartyId(COUNTERPARTY_ID);
		dto.setNotionalAmount(new BigDecimal(notional));
		dto.setExecutionPrice(new BigDecimal(price));
		dto.setSide(side);
		return dto;
	}

	@Test
	void executeRfq_deductsNotionalAndCreditAndReturnsExecutedRfq() {
		when(bondRepository.findById(BOND_ID)).thenReturn(Optional.of(bond));
		when(counterpartyRepository.findById(COUNTERPARTY_ID)).thenReturn(Optional.of(counterparty));
		when(rfqRepository.save(any(Rfq.class))).thenAnswer(invocation -> invocation.getArgument(0));

		final Rfq result = saga.executeRfq(rfq("2000000.00", "1995000.00", Side.BUY));

		assertThat(bond.getAvailableNotional()).isEqualByComparingTo("8000000.00");
		assertThat(counterparty.getAvailableCredit()).isEqualByComparingTo("3005000.00");
		assertThat(counterparty.getCreditLimit()).isEqualByComparingTo("5000000.00");
		assertThat(result.getStatus()).isEqualTo(RfqStatus.EXECUTED);
		assertThat(result.getSide()).isEqualTo(Side.BUY);
		assertThat(result.getBond()).isSameAs(bond);
		assertThat(result.getCounterparty()).isSameAs(counterparty);
		assertThat(result.getNotionalAmount()).isEqualByComparingTo("2000000.00");
		assertThat(result.getExecutionPrice()).isEqualByComparingTo("1995000.00");
	}

	@Test
	void executeRfq_ignoresClientSuppliedStatus() {
		when(bondRepository.findById(BOND_ID)).thenReturn(Optional.of(bond));
		when(counterpartyRepository.findById(COUNTERPARTY_ID)).thenReturn(Optional.of(counterparty));
		when(rfqRepository.save(any(Rfq.class))).thenAnswer(invocation -> invocation.getArgument(0));
		final RfqDto dto = rfq("1000000.00", "990000.00", Side.SELL);
		dto.setStatus(RfqStatus.PENDING);

		assertThat(saga.executeRfq(dto).getStatus()).isEqualTo(RfqStatus.EXECUTED);
	}

	@Test
	void executeRfq_allowsTradeThatUsesExactlyAllNotionalAndCredit() {
		when(bondRepository.findById(BOND_ID)).thenReturn(Optional.of(bond));
		when(counterpartyRepository.findById(COUNTERPARTY_ID)).thenReturn(Optional.of(counterparty));
		when(rfqRepository.save(any(Rfq.class))).thenAnswer(invocation -> invocation.getArgument(0));

		saga.executeRfq(rfq("10000000.00", "5000000.00", Side.BUY));

		assertThat(bond.getAvailableNotional()).isEqualByComparingTo("0");
		assertThat(counterparty.getAvailableCredit()).isEqualByComparingTo("0");
	}

	@Test
	void executeRfq_withInsufficientNotional_failsBeforeTouchingCredit() {
		when(bondRepository.findById(BOND_ID)).thenReturn(Optional.of(bond));
		when(counterpartyRepository.findById(COUNTERPARTY_ID)).thenReturn(Optional.of(counterparty));

		assertThatThrownBy(() -> saga.executeRfq(rfq("10000000.01", "1000.00", Side.BUY)))
				.isInstanceOf(InsufficientNotionalException.class);

		assertThat(bond.getAvailableNotional()).isEqualByComparingTo("10000000.00");
		assertThat(counterparty.getAvailableCredit()).isEqualByComparingTo("5000000.00");
		verify(rfqRepository, never()).save(any());
	}

	@Test
	void executeRfq_withInsufficientCredit_throwsAndPersistsNoRfq() {
		when(bondRepository.findById(BOND_ID)).thenReturn(Optional.of(bond));
		when(counterpartyRepository.findById(COUNTERPARTY_ID)).thenReturn(Optional.of(counterparty));

		assertThatThrownBy(() -> saga.executeRfq(rfq("1000000.00", "5000000.01", Side.BUY)))
				.isInstanceOf(InsufficientCreditException.class);

		assertThat(counterparty.getAvailableCredit()).isEqualByComparingTo("5000000.00");
		verify(rfqRepository, never()).save(any());
	}

	@Test
	void executeRfq_withUnknownBond_throwsNotFound() {
		when(bondRepository.findById(BOND_ID)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> saga.executeRfq(rfq("1.00", "1.00", Side.BUY)))
				.isInstanceOf(ResourceNotFoundException.class);
		verify(rfqRepository, never()).save(any());
	}

	@Test
	void executeRfq_withUnknownCounterparty_throwsNotFoundAndLeavesBondUntouched() {
		when(bondRepository.findById(BOND_ID)).thenReturn(Optional.of(bond));
		when(counterpartyRepository.findById(COUNTERPARTY_ID)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> saga.executeRfq(rfq("1000000.00", "990000.00", Side.BUY)))
				.isInstanceOf(ResourceNotFoundException.class);

		assertThat(bond.getAvailableNotional()).isEqualByComparingTo("10000000.00");
		verify(rfqRepository, never()).save(any());
	}
}
