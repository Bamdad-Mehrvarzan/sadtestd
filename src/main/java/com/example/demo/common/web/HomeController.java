package com.example.demo.common.web;

import com.example.demo.organizations.api.OrganizationApi;
import com.example.demo.organizations.api.OrganizationDto;
import org.springframework.security.core.Authentication;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;

import java.util.List;

@Controller
public class HomeController {

    private final OrganizationApi organizations;

    public HomeController(OrganizationApi organizations) {
        this.organizations = organizations;
    }

    @ModelAttribute("publicOffices")
    public List<OrganizationDto> publicOffices() {
        return organizations.findAllOrganizations().stream()
                .filter(org -> "OPT".equals(org.type()) && org.office() != null && org.office().isLocated())
                .sorted(java.util.Comparator.comparing(OrganizationDto::name)).toList();
    }

    /** Homepage pubblica con la mappa: sempre accessibile. */
    @GetMapping("/")
    public String index(CsrfToken csrfToken) {
        csrfToken.getToken();
        return "login";
    }

    /** Pagina di login separata. Se gia autenticato, redirect alla dashboard. */
    @GetMapping("/accedi")
    public String loginPage(Authentication authentication, CsrfToken csrfToken, jakarta.servlet.http.HttpServletRequest request) {
        if (authentication != null && !(authentication instanceof AnonymousAuthenticationToken)) {
            return "redirect:/requests?section=home";
        }
        request.getSession(true);
        csrfToken.getToken();
        return "accedi";
    }
}
