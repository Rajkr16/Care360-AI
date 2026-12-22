package com.care360.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.care360.dto.DatabaseHealthResponse;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;

class DatabaseHealthControllerTest {

	@Test
	void reportsDatabaseAvailableWhenConnectionCheckSucceeds() {
		JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
		when(jdbcTemplate.queryForObject("SELECT 1", Integer.class)).thenReturn(1);

		ResponseEntity<DatabaseHealthResponse> response =
				new DatabaseHealthController(jdbcTemplate).databaseHealth();

		assertEquals(HttpStatus.OK, response.getStatusCode());
		assertEquals("UP", response.getBody().status());
		assertEquals("available", response.getBody().database());
	}

	@Test
	void reportsDatabaseUnavailableWithoutExposingConnectionDetails() {
		JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
		when(jdbcTemplate.queryForObject("SELECT 1", Integer.class))
				.thenThrow(new DataAccessResourceFailureException("connection failed"));

		ResponseEntity<DatabaseHealthResponse> response =
				new DatabaseHealthController(jdbcTemplate).databaseHealth();

		assertEquals(HttpStatus.SERVICE_UNAVAILABLE, response.getStatusCode());
		assertEquals(new DatabaseHealthResponse("DOWN", "unavailable"), response.getBody());
	}
}
