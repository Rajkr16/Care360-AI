package com.care360.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record DepartmentRequest(
		@NotBlank(message = "Department name is required.")
		@Size(max = 100, message = "Department name must be 100 characters or fewer.")
		String name,
		@Size(max = 500, message = "Description must be 500 characters or fewer.")
		String description) {
}
