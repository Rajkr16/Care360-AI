package com.care360.dto;

import com.care360.entity.UserRole;

public record AuthResponse(String message, String redirectUrl, UserRole role) {
}
