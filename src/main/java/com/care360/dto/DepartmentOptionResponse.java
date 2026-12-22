package com.care360.dto;

import com.care360.entity.Department;

public record DepartmentOptionResponse(Long id, String name) {
	public static DepartmentOptionResponse from(Department department) {
		return new DepartmentOptionResponse(department.getId(), department.getName());
	}
}
