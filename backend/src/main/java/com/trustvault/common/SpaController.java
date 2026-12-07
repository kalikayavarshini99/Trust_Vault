package com.trustvault.common;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * When the React build is packaged in the JAR, browser routes such as /documents/123
 * must return index.html so React Router can render them. API paths are never listed here.
 */
@Controller
public class SpaController {

    @GetMapping({"/", "/login", "/register", "/dashboard", "/upload", "/profile",
            "/forbidden", "/not-found", "/documents/**", "/admin/**"})
    public String index() {
        return "forward:/index.html";
    }
}
