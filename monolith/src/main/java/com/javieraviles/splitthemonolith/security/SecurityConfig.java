package com.javieraviles.splitthemonolith.security;

import java.util.HashMap;
import java.util.Map;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configuration.WebSecurityConfigurerAdapter;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.javieraviles.splitthemonolith.security.ApiUsersProperties.ApiUser;

/**
 * Every endpoint requires HTTP Basic authentication. Counterparty users may
 * read bonds, their own counterparty and their own RFQs, and execute RFQs for
 * their own counterparty only. Everything else (credit/notional changes,
 * creation, deletion) is restricted to operators.
 */
@Configuration
@EnableWebSecurity
@EnableConfigurationProperties(ApiUsersProperties.class)
public class SecurityConfig extends WebSecurityConfigurerAdapter {

	private final ApiUsersProperties apiUsersProperties;

	public SecurityConfig(final ApiUsersProperties apiUsersProperties) {
		this.apiUsersProperties = apiUsersProperties;
	}

	@Override
	protected void configure(final HttpSecurity http) throws Exception {
		http.csrf().disable()
				.sessionManagement().sessionCreationPolicy(SessionCreationPolicy.STATELESS).and()
				.httpBasic().and()
				.authorizeRequests()
				.antMatchers("/error").permitAll()
				.mvcMatchers(HttpMethod.GET, "/bonds", "/bonds/{id}", "/counterparties/{id}", "/rfqs", "/rfqs/{id}")
				.authenticated()
				.mvcMatchers(HttpMethod.POST, "/rfqs").hasRole(Role.COUNTERPARTY.name())
				.anyRequest().hasRole(Role.OPERATOR.name());
	}

	@Bean
	PasswordEncoder passwordEncoder() {
		return PasswordEncoderFactories.createDelegatingPasswordEncoder();
	}

	@Bean
	UserDetailsService apiUserDetailsService() {
		final Map<String, ApiUser> users = new HashMap<>();
		for (final ApiUser user : apiUsersProperties.getUsers()) {
			if (user.getUsername() == null || user.getPassword() == null || user.getRole() == null) {
				throw new IllegalStateException("rfq.security.users entries need username, password and role");
			}
			if (user.getRole() == Role.COUNTERPARTY && user.getCounterpartyId() == null) {
				throw new IllegalStateException("Counterparty user " + user.getUsername() + " needs a counterparty-id");
			}
			users.put(user.getUsername(), user);
		}
		return username -> {
			final ApiUser user = users.get(username);
			if (user == null) {
				throw new UsernameNotFoundException(username);
			}
			return new TradingUser(user.getUsername(), user.getPassword(), user.getRole(), user.getCounterpartyId());
		};
	}
}
