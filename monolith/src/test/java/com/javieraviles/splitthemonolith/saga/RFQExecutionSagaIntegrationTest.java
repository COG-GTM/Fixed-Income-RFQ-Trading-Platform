package com.javieraviles.splitthemonolith.saga;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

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

// Covers RFQExecutionSaga against real JPA/H2 (README: "attempts to execute an RFQ in a single transaction"): commit, rollback, persistence.
@SpringBootTest(properties = "spring.datasource.generate-unique-name=true")
class RFQExecutionSagaIntegrationTest {

	@Autowired
	private RFQExecutionSaga saga;

	@Autowired
	private BondRepository bondRepository;

	@Autowired
	private CounterpartyRepository counterpartyRepository;

	@Autowired
	private RfqRepository rfqRepository;

	private RfqDto rfq(final Counterparty counterparty, final Bond bond, final String notional, final String price) {
		final RfqDto dto = new RfqDto();
		dto.setCounterpartyId(counterparty.getId());
		dto.setBondId(bond.getId());
		dto.setNotionalAmount(new BigDecimal(notional));
		dto.setExecutionPrice(new BigDecimal(price));
		dto.setSide(Side.BUY);
		return dto;
	}

	@Test
	void executeRfq_commitsInventoryCreditAndRfqTogether() {
		final Instant before = Instant.now();
		final Counterparty cp = counterpartyRepository
				.save(new Counterparty("Saga Commit Partners", "549300SAGACOMMIT0001", new BigDecimal("8000000.00")));
		final Bond bond = bondRepository.save(new Bond("US91282SAG01", "US Treasury", new BigDecimal("3.5000"),
				LocalDate.of(2034, 8, 15), new BigDecimal("6000000.00")));

		final Rfq executed = saga.executeRfq(rfq(cp, bond, "2500000.00", "2490625.00"));

		final Rfq stored = rfqRepository.findById(executed.getId()).orElseThrow(AssertionError::new);
		assertThat(stored.getStatus()).isEqualTo(RfqStatus.EXECUTED);
		assertThat(stored.getCounterparty().getId()).isEqualTo(cp.getId());
		assertThat(stored.getBond().getId()).isEqualTo(bond.getId());
		assertThat(stored.getNotionalAmount()).isEqualByComparingTo("2500000.00");
		assertThat(stored.getExecutionPrice()).isEqualByComparingTo("2490625.00");
		assertThat(stored.getCreatedAt()).isNotNull().isAfterOrEqualTo(before);
		assertThat(bondRepository.findById(bond.getId()).get().getAvailableNotional())
				.isEqualByComparingTo("3500000.00");
		assertThat(counterpartyRepository.findById(cp.getId()).get().getAvailableCredit())
				.isEqualByComparingTo("5509375.00");
	}

	@Test
	void executeRfq_withInsufficientCredit_rollsBackNotionalDeduction() {
		final Counterparty cp = counterpartyRepository
				.save(new Counterparty("Saga Rollback Fund", "549300SAGAROLLBK0001", new BigDecimal("1000000.00")));
		final Bond bond = bondRepository.save(new Bond("US91282SAG02", "US Treasury", new BigDecimal("3.5000"),
				LocalDate.of(2034, 8, 15), new BigDecimal("9000000.00")));
		final long rfqsBefore = rfqRepository.count();

		assertThatThrownBy(() -> saga.executeRfq(rfq(cp, bond, "2000000.00", "1998000.00")))
				.isInstanceOf(InsufficientCreditException.class);

		assertThat(bondRepository.findById(bond.getId()).get().getAvailableNotional())
				.isEqualByComparingTo("9000000.00");
		assertThat(counterpartyRepository.findById(cp.getId()).get().getAvailableCredit())
				.isEqualByComparingTo("1000000.00");
		assertThat(rfqRepository.count()).isEqualTo(rfqsBefore);
	}

	@Test
	void executeRfq_withInsufficientNotional_leavesCreditAndRfqsUnchanged() {
		final Counterparty cp = counterpartyRepository
				.save(new Counterparty("Saga Notional Advisors", "549300SAGANOTNL0001", new BigDecimal("9000000.00")));
		final Bond bond = bondRepository.save(new Bond("US91282SAG03", "US Treasury", new BigDecimal("3.5000"),
				LocalDate.of(2034, 8, 15), new BigDecimal("1000000.00")));
		final long rfqsBefore = rfqRepository.count();

		assertThatThrownBy(() -> saga.executeRfq(rfq(cp, bond, "1000000.01", "990000.00")))
				.isInstanceOf(InsufficientNotionalException.class);

		assertThat(bondRepository.findById(bond.getId()).get().getAvailableNotional())
				.isEqualByComparingTo("1000000.00");
		assertThat(counterpartyRepository.findById(cp.getId()).get().getAvailableCredit())
				.isEqualByComparingTo("9000000.00");
		assertThat(rfqRepository.count()).isEqualTo(rfqsBefore);
	}

	@Test
	void executeRfq_withUnknownCounterparty_leavesBondInventoryUnchanged() {
		final Bond bond = bondRepository.save(new Bond("US91282SAG04", "US Treasury", new BigDecimal("3.5000"),
				LocalDate.of(2034, 8, 15), new BigDecimal("4000000.00")));
		final RfqDto dto = new RfqDto();
		dto.setCounterpartyId(987654L);
		dto.setBondId(bond.getId());
		dto.setNotionalAmount(new BigDecimal("1000000.00"));
		dto.setExecutionPrice(new BigDecimal("990000.00"));
		dto.setSide(Side.BUY);

		assertThatThrownBy(() -> saga.executeRfq(dto)).isInstanceOf(ResourceNotFoundException.class);

		assertThat(bondRepository.findById(bond.getId()).get().getAvailableNotional())
				.isEqualByComparingTo("4000000.00");
	}

	@Test
	void sequentialRfqs_drainInventoryThenRejectWithoutLosingEarlierTrades() {
		final Counterparty cp = counterpartyRepository
				.save(new Counterparty("Saga Sequence Capital", "549300SAGASEQNC0001", new BigDecimal("20000000.00")));
		final Bond bond = bondRepository.save(new Bond("US91282SAG05", "US Treasury", new BigDecimal("3.5000"),
				LocalDate.of(2034, 8, 15), new BigDecimal("3000000.00")));

		final Rfq first = saga.executeRfq(rfq(cp, bond, "2000000.00", "1990000.00"));
		final Rfq second = saga.executeRfq(rfq(cp, bond, "1000000.00", "995000.00"));
		assertThatThrownBy(() -> saga.executeRfq(rfq(cp, bond, "0.01", "0.01")))
				.isInstanceOf(InsufficientNotionalException.class);

		assertThat(rfqRepository.findById(first.getId())).isPresent();
		assertThat(rfqRepository.findById(second.getId())).isPresent();
		assertThat(bondRepository.findById(bond.getId()).get().getAvailableNotional()).isEqualByComparingTo("0");
		assertThat(counterpartyRepository.findById(cp.getId()).get().getAvailableCredit())
				.isEqualByComparingTo("17015000.00");
	}
}
