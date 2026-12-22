package com.care360.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class AdminPageController {

	@GetMapping({"/admin", "/admin/"})
	public String dashboard() {
		return "redirect:/admin-dashboard.html";
	}
}
