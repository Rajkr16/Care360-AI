package com.care360.dto;

import com.care360.entity.CareUser;
import com.care360.entity.UserRole;

import java.time.LocalDateTime;

public record UserResponse(
		Long id,
		String fullName,
		String email,
		String mobileNumber,
		UserRole role,
		boolean active,
		Long departmentId,
		String department,
		boolean available,
		LocalDateTime createdAt) {

	public static UserResponse from(CareUser user) {
		return new UserResponse(
				user.getId(),
				user.getFullName(),
				user.getEmail(),
				user.getMobileNumber(),
				user.getRole(),
				user.isActive(),
				user.getDepartment() == null ? null : user.getDepartment().getId(),
				user.getDepartment() == null ? null : user.getDepartment().getName(),
				user.isAvailable(),
				user.getCreatedAt());
	}
}
