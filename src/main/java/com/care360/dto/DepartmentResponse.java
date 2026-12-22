package com.care360.dto;

import com.care360.entity.Department;

public record DepartmentResponse(Long id, String name, String description) {
	public static DepartmentResponse from(Department department) {
		return new DepartmentResponse(department.getId(), department.getName(), department.getDescription());
	}
}
