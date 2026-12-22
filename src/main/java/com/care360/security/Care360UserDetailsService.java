package com.care360.security;

import com.care360.entity.CareUser;
import com.care360.repository.UserRepository;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import java.util.Locale;

@Service
public class Care360UserDetailsService implements UserDetailsService {

	private final ObjectProvider<UserRepository> userRepositoryProvider;

	public Care360UserDetailsService(ObjectProvider<UserRepository> userRepositoryProvider) {
		this.userRepositoryProvider = userRepositoryProvider;
	}

	@Override
	public UserDetails loadUserByUsername(String email) throws UsernameNotFoundException {
		UserRepository userRepository = userRepositoryProvider.getIfAvailable();
		if (userRepository == null) {
			throw new UsernameNotFoundException("User account was not found.");
		}

		CareUser user = userRepository.findByEmailIgnoreCase(email.trim().toLowerCase(Locale.ROOT))
				.orElseThrow(() -> new UsernameNotFoundException("User account was not found."));

		return org.springframework.security.core.userdetails.User
				.withUsername(user.getEmail())
				.password(user.getPasswordHash())
				.roles(user.getRole().name())
				.disabled(!user.isActive())
				.build();
	}
}
