package com.care360.dto;

import com.care360.entity.CareUser;

public record DoctorResponse(Long id, String fullName, String department, boolean available) {
	public static DoctorResponse from(CareUser doctor) {
		return new DoctorResponse(
				doctor.getId(),
				doctor.getFullName(),
				doctor.getDepartment() == null ? "Unassigned" : doctor.getDepartment().getName(),
				doctor.isAvailable());
	}
}
