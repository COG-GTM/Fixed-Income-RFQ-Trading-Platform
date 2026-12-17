package com.javieraviles.splitthemonolith.security;

import java.util.ArrayList;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * API users, supplied through configuration (e.g. environment variables
 * RFQ_SECURITY_USERS_0_USERNAME, RFQ_SECURITY_USERS_0_PASSWORD, ...).
 * Passwords use Spring Security's {id}encoded format, e.g. {bcrypt}$2a$10$...
 */
@ConfigurationProperties(prefix = "rfq.security")
public class ApiUsersProperties {

	private List<ApiUser> users = new ArrayList<>();

	public List<ApiUser> getUsers() {
		return users;
	}

	public void setUsers(final List<ApiUser> users) {
		this.users = users;
	}

	public static class ApiUser {

		private String username;

		private String password;

		private Role role;

		private Long counterpartyId;

		public String getUsername() {
			return username;
		}

		public void setUsername(final String username) {
			this.username = username;
		}

		public String getPassword() {
			return password;
		}

		public void setPassword(final String password) {
			this.password = password;
		}

		public Role getRole() {
			return role;
		}

		public void setRole(final Role role) {
			this.role = role;
		}

		public Long getCounterpartyId() {
			return counterpartyId;
		}

		public void setCounterpartyId(final Long counterpartyId) {
			this.counterpartyId = counterpartyId;
		}
	}
}
