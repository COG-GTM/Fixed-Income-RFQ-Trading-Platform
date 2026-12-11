package com.javieraviles.splitthemonolith.security;

import java.util.Collections;

import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;

/**
 * Authenticated API caller. Counterparty users are bound to exactly one
 * counterparty; operators have no counterparty.
 */
public class TradingUser extends User {

	private static final long serialVersionUID = 1L;

	private final Role role;

	private final Long counterpartyId;

	public TradingUser(final String username, final String password, final Role role, final Long counterpartyId) {
		super(username, password, Collections.singletonList(new SimpleGrantedAuthority("ROLE_" + role.name())));
		this.role = role;
		this.counterpartyId = role == Role.COUNTERPARTY ? counterpartyId : null;
	}

	public Role getRole() {
		return role;
	}

	public Long getCounterpartyId() {
		return counterpartyId;
	}

	public boolean isOperator() {
		return role == Role.OPERATOR;
	}
}
