package com.example.demo;

import com.example.demo.common.security.PicusUserDetails;
import com.example.demo.identity.api.UserRole;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import static org.hamcrest.Matchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class DashboardNavigationTest {
    @Autowired MockMvc mvc;
    @Autowired com.example.demo.catalog.infrastructure.CatalogMeasureRepository measures;
    @Autowired com.example.demo.organizations.infrastructure.OrganizationRepository organizations;
    @Autowired com.example.demo.identity.infrastructure.UserRepository users;

    @Test
    void catalogFormRespectsUncheckedActiveCheckboxAndReturnsToCatalog() throws Exception {
        mvc.perform(post("/requests/catalog/create").with(user(account(UserRole.BANCO))).with(csrf())
                .param("code", "MIS-UI-TEST").param("title", "Misura di test"))
                .andExpect(redirectedUrl("/requests?section=catalog"))
                .andExpect(flash().attributeExists("successMessage"));
        assertFalse(measures.findById("MIS-UI-TEST").orElseThrow().isActive());
    }

    @Test
    void registrationStillCreatesBothOptAndOperatorAccounts() throws Exception {
        for (String type : new String[]{"OPT", "OPERATORE"}) {
            String id = "UI-" + type;
            String username = "ui_" + type.toLowerCase();
            mvc.perform(post("/requests/register-opt").with(user(account(UserRole.BANCO))).with(csrf())
                    .param("entityType", type).param("optId", id).param("optName", "Anagrafica " + type)
                    .param("username", username).param("password", "password-demo").param("address", "Via Roma 12").param("city", "Napoli").param("postcode", "80142"))
                    .andExpect(redirectedUrl("/requests?section=organizations"))
                    .andExpect(flash().attributeExists("successMessage"));
            assertEquals(type, organizations.findById(id).orElseThrow().getType());
            assertEquals("Via Roma 12", organizations.findById(id).orElseThrow().getOffice().getAddress());
            assertFalse(organizations.findById(id).orElseThrow().getOffice().isDemo());
            assertNull(organizations.findById(id).orElseThrow().getOffice().getLatitude());
            assertNull(organizations.findById(id).orElseThrow().getOffice().getLongitude());
            assertEquals(UserRole.valueOf(type), users.findById(username).orElseThrow().getRole());
        }
    }
    private PicusUserDetails account(UserRole role) {
        return new PicusUserDetails(role.name().toLowerCase(), "", role, role == UserRole.BANCO ? "BANCO" : "OPT-1");
    }

    @Test
    void homeRendersForEveryRoleWithRealMetricsAndWithoutQuickAccess() throws Exception {
        for (var role : UserRole.values()) {
            mvc.perform(get("/requests").param("section", "home").with(user(account(role))))
                    .andExpect(status().isOk()).andExpect(model().attribute("activeSection", "home"))
                    .andExpect(model().attributeExists("attentionRequests", "totalRequestCount", "homeRequesterNames", "homeMeasureTitles"))
                    .andExpect(content().string(containsString("Banco Alimentare")))
                    .andExpect(content().string(containsString("picus-network-mark")))
                    .andExpect(content().string(not(containsString("Accesso rapido"))))
                    .andExpect(content().string(not(containsString("id=\"requestTable\""))));
        }
    }

    @Test
    void bancoTabsRetainRegistrationAndCatalogActions() throws Exception {
        var banco = user(account(UserRole.BANCO));
        mvc.perform(get("/requests?section=home").with(banco))
                .andExpect(model().attribute("homeRequesterNames", hasEntry("OPT-1", "Caritas Territoriale")))
                .andExpect(model().attribute("homeMeasureTitles", hasEntry("MIS-01", "Beni di prima necessità e pacco viveri")))
                .andExpect(content().string(containsString("OPT richiedente:")))
                .andExpect(content().string(containsString("Aggiungi OPT / Operatore")))
                .andExpect(content().string(containsString("Richieste da gestire")));
        mvc.perform(get("/requests?section=organizations").with(banco)).andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"organizzazioni\"")))
                .andExpect(content().string(containsString("/requests/register-opt")))
                .andExpect(content().string(not(containsString("id=\"catalogTable\""))));
        mvc.perform(get("/requests?section=catalog").with(banco)).andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"catalogTable\"")))
                .andExpect(content().string(containsString("/requests/catalog/create")))
                .andExpect(content().string(containsString("/requests/catalog/edit")))
                .andExpect(content().string(containsString("/requests/catalog/delete")));
    }

    @Test
    void partnerTabsAndPermissionsArePreserved() throws Exception {
        for (var role : new UserRole[]{UserRole.OPT, UserRole.OPERATORE}) {
            var actor = user(account(role));
            mvc.perform(get("/requests?section=tasks").with(actor)).andExpect(status().isOk())
                    .andExpect(model().attribute("activeSection", "tasks"));
            mvc.perform(get("/requests?section=services").with(actor)).andExpect(status().isOk())
                    .andExpect(content().string(containsString("/requests/my-measures")))
                    .andExpect(content().string(not(containsString("/requests/register-opt"))));
            mvc.perform(get("/requests?section=catalog").with(actor))
                    .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("errorMessage"));
            mvc.perform(get("/requests?section=organizations").with(actor))
                    .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("errorMessage"));
        }
    }

    @Test
    void entryPointAndLogoAreAvailable() throws Exception {
        // La homepage / ora serve la mappa pubblica (view login) sia per anonimi che per autenticati
        mvc.perform(get("/").with(user(account(UserRole.BANCO))))
                .andExpect(status().isOk());
        mvc.perform(get("/images/banco-alimentare.png")).andExpect(status().isOk())
                .andExpect(content().contentType("image/png"));
    }
}
