package com.care360.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record ProfileUpdateRequest(
		@NotBlank(message = "Full name is required.")
		@Size(max = 120, message = "Full name must be 120 characters or fewer.")
		String fullName,
		@NotBlank(message = "Mobile number is required.")
		@Pattern(regexp = "^\\+?[0-9][0-9 ().-]{6,23}$", message = "Enter a valid mobile number.")
		String mobileNumber) {
}
