package com.care360.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record UserRegistrationRequest(
		@NotBlank(message = "Full name is required.")
		@Size(max = 120, message = "Full name must be 120 characters or fewer.")
		String fullName,

		@NotBlank(message = "Email address is required.")
		@Email(message = "Enter a valid email address.")
		@Size(max = 254, message = "Email address is too long.")
		String email,

		@NotBlank(message = "Mobile number is required.")
		@Pattern(
				regexp = "^\\+?[0-9][0-9 ().-]{6,23}$",
				message = "Enter a valid mobile number.")
		String mobileNumber,

		@NotBlank(message = "Password is required.")
		@Size(min = 8, max = 72, message = "Password must be between 8 and 72 characters.")
		String password,

		@NotBlank(message = "Please confirm your password.")
		String confirmPassword) {

		@AssertTrue(message = "Passwords do not match.")
		public boolean isPasswordConfirmationValid() {
			return password == null || confirmPassword == null || password.equals(confirmPassword);
		}
}
