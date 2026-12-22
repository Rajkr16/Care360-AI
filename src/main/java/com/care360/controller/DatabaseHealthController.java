package com.care360.controller;

import com.care360.dto.DatabaseHealthResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/health")
@Profile("mysql")
public class DatabaseHealthController {

	private static final Logger logger = LoggerFactory.getLogger(DatabaseHealthController.class);

	private final JdbcTemplate jdbcTemplate;

	public DatabaseHealthController(JdbcTemplate jdbcTemplate) {
		this.jdbcTemplate = jdbcTemplate;
	}

	@GetMapping("/database")
	public ResponseEntity<DatabaseHealthResponse> databaseHealth() {
		try {
			Integer result = jdbcTemplate.queryForObject("SELECT 1", Integer.class);
			if (!Integer.valueOf(1).equals(result)) {
				logger.error("Database health check returned an unexpected result");
				return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
						.body(new DatabaseHealthResponse("DOWN", "unavailable"));
			}
			return ResponseEntity.ok(new DatabaseHealthResponse("UP", "available"));
		} catch (DataAccessException exception) {
			logger.warn("Database health check failed: {}",
					exception.getMostSpecificCause().getClass().getSimpleName());
			return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
					.body(new DatabaseHealthResponse("DOWN", "unavailable"));
		}
	}
}
