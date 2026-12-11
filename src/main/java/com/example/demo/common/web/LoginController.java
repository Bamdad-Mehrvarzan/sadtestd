package com.example.demo.common.web;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class LoginController {

    private final com.example.demo.organizations.api.OrganizationApi organizations;
    public LoginController(com.example.demo.organizations.api.OrganizationApi organizations) { this.organizations=organizations; }

    @org.springframework.web.bind.annotation.ModelAttribute("publicOffices")
    public java.util.List<com.example.demo.organizations.api.OrganizationDto> publicOffices() {
        return organizations.findAllOrganizations().stream()
            .filter(org -> "OPT".equals(org.type()) && org.office()!=null && org.office().isLocated())
            .sorted(java.util.Comparator.comparing(com.example.demo.organizations.api.OrganizationDto::name)).toList();
    }

    @GetMapping("/login")
    public String login(org.springframework.security.web.csrf.CsrfToken csrfToken) {
        // The public directory can flush the response before the login form is rendered.
        // Resolve the deferred token now, while its session cookie can still be written.
        csrfToken.getToken();
        return "login";
    }
}
