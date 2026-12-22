package com.care360.exception;

public class InactiveAccountException extends RuntimeException {
	public InactiveAccountException() {
		super("This account is disabled.");
	}
}
