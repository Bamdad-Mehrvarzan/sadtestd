package com.example.demo.requests;

import com.example.demo.common.security.PicusUserDetails;
import com.example.demo.identity.api.UserRole;
import com.example.demo.requests.domain.AssignmentStatus;
import com.example.demo.requests.domain.RequestStatus;
import com.example.demo.requests.domain.ServiceRequest;
import com.example.demo.requests.domain.ServiceRequestRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class RequesterStatusViewTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ServiceRequestRepository repository;

    @Test
    void domainLabelsDifferentiateRequesterAndProviderView() {
        ServiceRequest req = new ServiceRequest("REQ-STATUS-" + UUID.randomUUID(), "OPT-1", "MIS-01", "Richiesta prova");
        assertEquals("Inviata", req.getProgressLabel());
        assertEquals("Inviata", req.getRequesterProgressLabel());

        req.startReview();
        req.assignProvider("OPT-2");
        assertEquals(RequestStatus.IN_PROGRAMMAZIONE, req.getStatus());
        assertEquals(AssignmentStatus.IN_ATTESA, req.getAssignmentStatus());
        assertEquals("In attesa di accettazione", req.getProgressLabel());
        assertEquals("In lavorazione", req.getRequesterProgressLabel());

        req.acceptAssignment();
        assertEquals(AssignmentStatus.ACCETTATO, req.getAssignmentStatus());
        assertEquals("Incarico accettato", req.getProgressLabel());
        assertEquals("In lavorazione", req.getRequesterProgressLabel());

        com.example.demo.TestAppointments.confirm(req);
        req.complete("Fornitura completata con successo");
        assertEquals(RequestStatus.COMPLETATA, req.getStatus());
        assertEquals("Completata", req.getProgressLabel());
        assertEquals("Completata", req.getRequesterProgressLabel());
    }

    @Test
    void requestingOptSeesInLavorazioneAndNotInternalAssignmentStates() throws Exception {
        ServiceRequest req = new ServiceRequest("REQ-TST-" + UUID.randomUUID(), "OPT-1", "MIS-01", "Richiesta per test visibilità");
        req.startReview();
        req.assignProvider("OPT-2");
        req = repository.save(req);
        Long id = req.getId();

        var opt1User = user(new PicusUserDetails("opt1", "password", UserRole.OPT, "OPT-1"));
        var opt2User = user(new PicusUserDetails("opt2", "password", UserRole.OPT, "OPT-2"));
        var bancoUser = user(new PicusUserDetails("admin_banco", "password", UserRole.BANCO, "BANCO"));

        // 1. L'OPT richiedente (OPT-1) consulta l'elenco richieste:
        // Deve vedere "In lavorazione" e NON "In attesa di accettazione"
        mvc.perform(get("/requests").with(opt1User))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("In lavorazione")));

        // 2. L'OPT richiedente (OPT-1) apre la pagina di dettaglio del ticket:
        // - Vede "In lavorazione" nel badge
        // - NON vede "In attesa di accettazione"
        // - NON vede i pulsanti operativi di accettazione/rifiuto incarico
        mvc.perform(get("/requests/" + id).with(opt1User))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("In lavorazione")))
                .andExpect(content().string(not(containsString("In attesa di accettazione"))))
                .andExpect(content().string(not(containsString("Accetta incarico"))))
                .andExpect(content().string(not(containsString("Erogatore assegnato"))))
                .andExpect(content().string(not(containsString("OPT-2"))));

        // 3. L'OPT erogatrice assegnata (OPT-2) apre la pagina di dettaglio del proprio incarico:
        // Deve vedere lo stato interno di assegnazione e i pulsanti di risposta
        mvc.perform(get("/requests/" + id).with(opt2User))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("In attesa di accettazione")))
                .andExpect(content().string(containsString("Accetta incarico")));

        // 4. Il Banco apre la pagina di dettaglio:
        // Deve vedere lo stato operativo completo
        mvc.perform(get("/requests/" + id).with(bancoUser))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("In attesa di accettazione")));
    }
}
