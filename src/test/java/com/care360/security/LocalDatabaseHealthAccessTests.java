package com.care360.security;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = {
		"spring.datasource.url=jdbc:h2:mem:care360_local_health_test;MODE=MySQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
		"spring.datasource.username=sa",
		"spring.datasource.password="
})
@AutoConfigureMockMvc
@ActiveProfiles({"test", "mysql", "local"})
class LocalDatabaseHealthAccessTests {

	@Autowired
	private MockMvc mockMvc;

	@Test
	void localDatabaseHealthGetIsPublicAndReturnsOnlyMinimalStatus() throws Exception {
		mockMvc.perform(get("/api/health/database"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("UP"))
				.andExpect(jsonPath("$.database").value("available"))
				.andExpect(jsonPath("$.username").doesNotExist())
				.andExpect(jsonPath("$.password").doesNotExist());
	}

	@Test
	void otherHealthMethodsStillRequireAuthentication() throws Exception {
		mockMvc.perform(post("/api/health/database").with(csrf()))
				.andExpect(status().isUnauthorized());
	}
}
