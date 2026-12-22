package com.care360.controller;

import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class CsrfController {

	@GetMapping("/csrf")
	public Map<String, String> csrfToken(CsrfToken csrfToken) {
		return Map.of("token", csrfToken.getToken());
	}
}
