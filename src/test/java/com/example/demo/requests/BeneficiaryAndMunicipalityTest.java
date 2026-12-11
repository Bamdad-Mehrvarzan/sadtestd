package com.example.demo.requests;

import com.example.demo.common.security.PicusUserDetails;
import com.example.demo.identity.api.UserRole;
import com.example.demo.requests.application.RequestService;
import com.example.demo.requests.domain.ServiceRequest;
import com.example.demo.requests.domain.ServiceRequestRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.hamcrest.Matchers.containsString;

@SpringBootTest
@AutoConfigureMockMvc
class BeneficiaryAndMunicipalityTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private RequestService requestService;

    @Autowired
    private ServiceRequestRepository repository;

    @Test
    void domainModelHandlesBeneficiaryTypeAndMunicipality() {
        ServiceRequest single = new ServiceRequest("TEST-S1", "OPT-1", "MIS-01", "Beni alimentari", "SINGOLO", 1, "Napoli");
        assertFalse(single.isNucleoFamiliare());
        assertEquals("SINGOLO", single.getBeneficiaryType());
        assertEquals(1, single.getPeopleCount());
        assertEquals("Napoli", single.getOriginMunicipality());
        assertEquals("Singola persona", single.getBeneficiaryBadge());
        assertEquals("Singola persona · Napoli", single.getBeneficiarySummary());

        ServiceRequest family = new ServiceRequest("TEST-F1", "OPT-1", "MIS-01", "Supporto famiglia numerosa", "NUCLEO_FAMILIARE", 5, "Salerno");
        assertTrue(family.isNucleoFamiliare());
        assertEquals("NUCLEO_FAMILIARE", family.getBeneficiaryType());
        assertEquals(5, family.getPeopleCount());
        assertEquals("Salerno", family.getOriginMunicipality());
        assertEquals("Nucleo familiare (5)", family.getBeneficiaryBadge());
        assertEquals("Nucleo familiare (5 persone) · Salerno", family.getBeneficiarySummary());
    }

    @Test
    void optCanSubmitFamilyRequestWithMunicipality() throws Exception {
        var optUser = user(new PicusUserDetails("opt1", "password", UserRole.OPT, "OPT-1"));

        // GET del form per verificare che contenga i nuovi campi e le due opzioni con icone
        mvc.perform(get("/requests/new").with(optUser))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Singola persona")))
                .andExpect(content().string(containsString("Nucleo familiare")))
                .andExpect(content().string(containsString("Numero Componenti del Nucleo Familiare")))
                .andExpect(content().string(containsString("Comune richiedente")));

        // POST creazione nuova richiesta per nucleo familiare a Napoli
        var result = mvc.perform(post("/requests").param("assistedPhone","3331234567")
                        .with(optUser)
                        .with(csrf())
                        .param("measureCode", "MIS-01")
                        .param("beneficiaryType", "NUCLEO_FAMILIARE")
                        .param("peopleCount", "4")
                        .param("originMunicipality", "Napoli")
                        .param("description", "Famiglia di 4 persone con 2 minori bisognosi di pacco viveri"))
                .andExpect(status().is3xxRedirection())
                .andReturn();

        String redirectedUrl = result.getResponse().getRedirectedUrl();
        assertNotNull(redirectedUrl);
        assertTrue(redirectedUrl.startsWith("/requests/"));

        Long requestId = Long.parseLong(redirectedUrl.substring("/requests/".length()));
        ServiceRequest saved = repository.findById(requestId).orElseThrow();

        assertTrue(saved.isNucleoFamiliare());
        assertEquals(4, saved.getPeopleCount());
        assertEquals("Napoli", saved.getOriginMunicipality());

        // Verifica che la pagina di dettaglio mostri i dati del nucleo familiare e comune
        mvc.perform(get("/requests/" + requestId).with(optUser))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Nucleo familiare (4 persone)")))
                .andExpect(content().string(containsString("Napoli")));
    }

    @Test
    void optCanSubmitSinglePersonRequestWithMunicipality() throws Exception {
        var optUser = user(new PicusUserDetails("opt2", "password", UserRole.OPT, "OPT-2"));

        // POST creazione nuova richiesta per singola persona ad Aversa (come nello screenshot dell'utente)
        var result = mvc.perform(post("/requests").param("assistedPhone","3331234567")
                        .with(optUser)
                        .with(csrf())
                        .param("measureCode", "MIS-05")
                        .param("beneficiaryType", "SINGOLO")
                        .param("peopleCount", "1")
                        .param("originMunicipality", "Aversa")
                        .param("description", "Dispositivo informatico per studente singolo ad Aversa"))
                .andExpect(status().is3xxRedirection())
                .andReturn();

        String redirectedUrl = result.getResponse().getRedirectedUrl();
        assertNotNull(redirectedUrl);
        assertTrue(redirectedUrl.startsWith("/requests/"));

        Long requestId = Long.parseLong(redirectedUrl.substring("/requests/".length()));
        ServiceRequest saved = repository.findById(requestId).orElseThrow();

        assertFalse(saved.isNucleoFamiliare());
        assertEquals("SINGOLO", saved.getBeneficiaryType());
        assertEquals(1, saved.getPeopleCount());
        assertEquals("Aversa", saved.getOriginMunicipality());

        // Verifica che la pagina di dettaglio mostri "Singola persona" e "Aversa"
        mvc.perform(get("/requests/" + requestId).with(optUser))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Singola persona")))
                .andExpect(content().string(containsString("Aversa")));
    }
}
