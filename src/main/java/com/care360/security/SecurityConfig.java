package com.care360.security;

import com.care360.entity.UserRole;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.security.web.util.matcher.RequestMatcher;

@Configuration
@EnableMethodSecurity
public class SecurityConfig {

	@Bean
	SecurityFilterChain securityFilterChain(
			HttpSecurity http,
			@Value("${server.servlet.session.cookie.secure:false}") boolean secureCookies,
			Environment environment) throws Exception {
		CookieCsrfTokenRepository csrfTokenRepository = CookieCsrfTokenRepository.withHttpOnlyFalse();
		csrfTokenRepository.setCookieCustomizer(cookie ->
				cookie.path("/").sameSite("Lax").secure(secureCookies));

		RequestMatcher apiRequest = request -> {
			String contextPath = request.getContextPath();
			String requestUri = request.getRequestURI();
			return requestUri != null
					&& requestUri.startsWith((contextPath == null ? "" : contextPath) + "/api/");
		};

		http
				.csrf(csrf -> csrf
						.csrfTokenRepository(csrfTokenRepository)
						.csrfTokenRequestHandler(new CsrfTokenRequestAttributeHandler()))
				.authorizeHttpRequests(authorize -> {
					authorize.requestMatchers(
									"/",
									"/index.html",
									"/login.html",
									"/register.html",
									"/css/**",
									"/js/**",
									"/images/**",
									"/favicon.ico",
									"/api/auth/csrf",
									"/api/auth/register",
									"/api/auth/login")
							.permitAll();
					if (environment.acceptsProfiles(Profiles.of("local"))) {
						authorize.requestMatchers(HttpMethod.GET, "/api/health/database").permitAll();
					}
					authorize.requestMatchers(HttpMethod.GET, "/api/directory/**").permitAll();
					authorize.requestMatchers("/patient-dashboard.html").hasRole("PATIENT")
							.requestMatchers("/doctor-dashboard.html").hasRole("DOCTOR")
							.requestMatchers("/admin", "/admin/").hasRole("ADMIN")
							.requestMatchers("/admin-dashboard.html").hasRole("ADMIN")
							.requestMatchers("/api/admin/**").hasRole("ADMIN")
							.requestMatchers("/api/doctor/**").hasAnyRole("DOCTOR", "ADMIN")
							.requestMatchers("/api/patient/**").hasRole("PATIENT")
							.requestMatchers("/api/**").authenticated()
							.anyRequest().permitAll();
				})
				.formLogin(form -> form
						.loginPage("/login.html")
						.loginProcessingUrl("/api/auth/login")
						.usernameParameter("email")
						.passwordParameter("password")
						.successHandler((request, response, authentication) ->
								writeLoginSuccess(response, authentication))
						.failureHandler((request, response, exception) ->
								writeJson(response, HttpServletResponse.SC_UNAUTHORIZED,
										"{\"message\":\"Invalid email or password.\"}")))
				.logout(logout -> logout
						.logoutUrl("/api/auth/logout")
						.invalidateHttpSession(true)
						.clearAuthentication(true)
						.deleteCookies("JSESSIONID", "XSRF-TOKEN")
						.logoutSuccessHandler((request, response, authentication) ->
								writeJson(response, HttpServletResponse.SC_OK,
										"{\"message\":\"You have been logged out.\"}")))
				.sessionManagement(session -> session
						.sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED)
						.sessionFixation(fixation -> fixation.changeSessionId()))
				.exceptionHandling(exception -> exception
						.authenticationEntryPoint((request, response, authException) -> {
							if (apiRequest.matches(request)) {
								writeJson(response, HttpServletResponse.SC_UNAUTHORIZED,
										"{\"message\":\"Authentication is required.\"}");
							} else {
								response.sendRedirect("/login.html");
							}
						})
						.accessDeniedHandler((request, response, accessDeniedException) -> {
							if (apiRequest.matches(request)) {
								writeJson(response, HttpServletResponse.SC_FORBIDDEN,
										"{\"message\":\"You are not authorized to access this resource.\"}");
							} else {
								response.sendError(HttpServletResponse.SC_FORBIDDEN);
							}
						}));

		return http.build();
	}

	@Bean
	PasswordEncoder passwordEncoder() {
		return new BCryptPasswordEncoder();
	}

	@Bean
	AuthenticationManager authenticationManager(AuthenticationConfiguration configuration) throws Exception {
		return configuration.getAuthenticationManager();
	}

	private void writeLoginSuccess(
			HttpServletResponse response,
			Authentication authentication) throws java.io.IOException {
		UserRole role = authentication.getAuthorities().stream()
				.map(GrantedAuthority::getAuthority)
				.filter(authority -> authority.startsWith("ROLE_"))
				.map(authority -> authority.substring("ROLE_".length()))
				.map(UserRole::valueOf)
				.findFirst()
				.orElseThrow(() -> new IllegalStateException("Authenticated account has no assigned role."));
		String dashboard = switch (role) {
			case PATIENT -> "/patient-dashboard.html";
			case DOCTOR -> "/doctor-dashboard.html";
			case ADMIN -> "/admin-dashboard.html";
		};
		writeJson(response, HttpServletResponse.SC_OK,
				"{\"message\":\"Login successful.\",\"redirectUrl\":\"" + dashboard
						+ "\",\"role\":\"" + role.name() + "\"}");
	}

	private void writeJson(
			HttpServletResponse response,
			int status,
			String body) throws java.io.IOException {
		response.setStatus(status);
		response.setContentType("application/json");
		response.setCharacterEncoding("UTF-8");
		response.getWriter().write(body);
	}
}
