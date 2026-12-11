package com.example.demo;

import com.example.demo.common.security.PicusUserDetails;
import com.example.demo.identity.api.UserRole;
import com.example.demo.requests.domain.*;
import com.example.demo.requests.web.BancoWorkflowView;
import com.example.demo.requests.infrastructure.SpringDataServiceRequestRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;
import java.nio.file.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.hamcrest.Matchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest @AutoConfigureMockMvc @Transactional
class BancoWorkflowBarTest {
    @Autowired MockMvc mvc;
    @Autowired SpringDataServiceRequestRepository requests;
    private PicusUserDetails actor(UserRole role,String organization) { return new PicusUserDetails("workflow-bar-test","",role,organization); }
    private PicusUserDetails banco() { return actor(UserRole.BANCO,"BANCO"); }
    private ServiceRequest sent() { return requests.saveAndFlush(new ServiceRequest("BAR-"+UUID.randomUUID(),"OPT-1","MIS-03","Prova barra operativa","SINGOLO",1,"Aversa (CE)")); }
    private ServiceRequest pending() { var req=sent();req.startReview();req.assignProvider("OPT-2");return req; }
    private String html(ServiceRequest req) throws Exception { return mvc.perform(get("/requests/"+req.getId()).with(user(banco()))).andExpect(status().isOk()).andReturn().getResponse().getContentAsString(); }
    private void preview(String name,String html) throws Exception {
        String directory=System.getProperty("picus.preview.dir");
        if(directory!=null){Files.createDirectories(Path.of(directory));Files.writeString(Path.of(directory,name),html);}
    }
    @Test void sentRequestStartsWithIntakeAndThenShowsAssignmentOnSameTicket() throws Exception {
        var req=sent();var id=req.getId();var code=req.getCode();
        var page=html(req);assertTrue(page.contains("data-workflow-state=\"INVIATA\""));assertTrue(page.contains("Prendi in carico</button>"));
        assertTrue(page.contains("/requests/"+id+"/start-review"));assertFalse(page.contains("Situazione operativa"));
        assertFalse(page.contains("id=\"ticket-management\""));preview("banco-sent.html",page);
        mvc.perform(post("/requests/"+id+"/start-review").with(user(banco())).with(csrf())).andExpect(flash().attributeExists("successMessage"));
        assertEquals(code,req.getCode());assertEquals(RequestStatus.IN_PROGRAMMAZIONE,req.getStatus());
        page=html(req);assertTrue(page.contains("data-workflow-state=\"DA_ASSEGNARE\""));assertTrue(page.contains("Assegna erogatore</a>"));
        assertTrue(page.contains("data-provider-picker-inline"));
        assertFalse(page.contains("data-provider-picker-modal"));
        assertFalse(page.contains("/requests/"+id+"/start-review"));preview("banco-review.html",page);
    }
    @Test void pendingAssignmentWaitsForProviderAndNeverOffersBancoAcceptance() throws Exception {
        var req=pending();var page=html(req);
        assertTrue(page.contains("data-workflow-state=\"IN_ATTESA\""));assertTrue(page.contains("In attesa dell&#39;erogatore" )||page.contains("In attesa dell'erogatore"));
        assertTrue(page.contains("Gestisci incarico"));assertTrue(page.contains("Cambia erogatore"));assertTrue(page.contains("Revoca incarico"));
        assertFalse(page.contains("ticket-appointment-button"));
        assertFalse(page.contains("ticket-complete-button"));
        assertFalse(page.contains("/accept-assignment"));assertFalse(page.contains("/decline-assignment"));preview("banco-pending.html",page);
    }
    @Test void acceptedAndBookedTicketsPromoteTheCorrectAction() throws Exception {
        var req=pending();req.acceptAssignment();var page=html(req);
        assertTrue(page.contains("data-workflow-state=\"ACCETTATO\""));
        assertTrue(page.matches("(?s).*<a(?=[^>]*ticket-appointment-button)(?=[^>]*banco-primary-action)[^>]*>Inserisci appuntamento</a>.*"));
        assertFalse(page.contains("ticket-complete-button"));preview("banco-accepted.html",page);
        TestAppointments.confirm(req);page=html(req);assertTrue(page.contains("data-workflow-state=\"APPUNTAMENTO_CONFERMATO\""));
        assertFalse(page.contains("ticket-complete-button"));
        assertTrue(page.contains("Modifica appuntamento"));assertFalse(page.contains("id=\"completionForm\""));assertTrue(page.contains("/requests/"+req.getId()+"/complete"));
        assertTrue(page.indexOf("ticket-close-button")<page.indexOf("banco-workflow-steps"));
        assertTrue(page.matches("(?s).*<button(?=[^>]*ticket-manage-button)(?=[^>]*disabled)[^>]*>Gestisci incarico</button>.*"));
        assertFalse(page.contains("id=\"ticket-management\""));assertFalse(page.contains("id=\"revoke-panel\""));preview("banco-booked.html",page);
    }
    @Test void rejectionAndRevocationReturnToAssignmentAndKeepTheirOriginalReasons() throws Exception {
        var req=pending();var id=req.getId();var code=req.getCode();req.declineAssignment("Disponibilità esaurita");
        var page=html(req);assertTrue(page.contains("Riassegna erogatore"));assertTrue(page.contains("Rifiutato da:"));assertTrue(page.contains("Disponibilità esaurita"));
        mvc.perform(post("/requests/"+id+"/assign-provider").with(user(banco())).with(csrf()).param("providerOptId","OPT-04"))
                .andExpect(flash().attributeExists("successMessage"));
        assertEquals(code,req.getCode());assertEquals("IN_ATTESA",BancoWorkflowView.from(req).state());
        req.acceptAssignment();
        mvc.perform(post("/requests/"+id+"/revoke-assignment").with(user(banco())).with(csrf()).param("reason","Revoca concordata"))
                .andExpect(flash().attributeExists("successMessage"));
        assertNull(req.getAppointment());assertEquals("DA_ASSEGNARE",BancoWorkflowView.from(req).state());
        page=html(req);assertTrue(page.contains("Revoca concordata"));assertTrue(page.contains("Disponibilità esaurita"));assertEquals(code,req.getCode());
    }
    @Test void recentHistoryIsHorizontalChronologicalAndOlderEventsRemainExpandable() throws Exception {
        var req=pending();req.acceptAssignment();TestAppointments.confirm(req);TestAppointments.confirm(req);var page=html(req);
        int recent=page.indexOf("aria-label=\"Ultime operazioni in ordine cronologico\""),disclosure=page.indexOf("class=\"banco-history-older\"");
        assertTrue(recent>=0 && disclosure>recent);
        int accepted=page.indexOf("Accettato dall",recent),confirmed=page.indexOf("Appuntamento confermato dal Banco",recent),updated=page.indexOf("Appuntamento aggiornato dal Banco",recent);
        assertTrue(accepted<confirmed && confirmed<updated && updated<disclosure);
        assertTrue(page.indexOf("Assegnato dal Banco",disclosure)>disclosure);
        assertTrue(page.matches("(?s).*<details(?=[^>]*class=\"banco-history-older\")(?![^>]*\\bopen\\b)[^>]*>.*"));
        assertTrue(page.contains("Mostra eventi precedenti e appuntamenti"));
        assertFalse(page.contains("ticket-completion-callout"));assertFalse(page.contains("ticket-complete-button"));
        preview("banco-horizontal-history.html",page);
    }
    @Test void terminalTicketsHaveNoActiveAssignmentOrCompletionControlsAndPartnersDoNotSeeTheBar() throws Exception {
        var req=pending();req.acceptAssignment();TestAppointments.confirm(req);req.complete("Servizio erogato");var page=html(req);
        assertTrue(page.contains("data-workflow-state=\"COMPLETATA\""));assertTrue(page.contains("Ticket completato"));
        assertFalse(page.contains("/requests/"+req.getId()+"/start-review"));assertFalse(page.contains("/requests/"+req.getId()+"/complete"));
        assertFalse(page.contains("/requests/"+req.getId()+"/assign-provider"));assertTrue(page.contains("Elimina Richiesta"));
        for(var user:List.of(actor(UserRole.OPT,"OPT-1"),actor(UserRole.OPT,"OPT-2"))) {
            mvc.perform(get("/requests/"+req.getId()).with(user(user))).andExpect(status().isOk())
                    .andExpect(content().string(not(containsString("data-workflow-state="))))
                    .andExpect(content().string(containsString("Avanzamento della richiesta")));
        }
    }
    @Test void closeWithoutServiceIsAvailableFromNewRequestAndRadiusKeepsAssignmentSelected() throws Exception {
        var req=sent();var page=html(req);assertTrue(page.contains("Chiudi senza erogazione"));assertTrue(page.contains("/requests/"+req.getId()+"/reject"));
        req.startReview();
        mvc.perform(get("/requests/"+req.getId()).with(user(banco())).param("radiusKm","25")).andExpect(status().isOk())
                .andExpect(model().attribute("ticketPanel","assignment"))
                .andExpect(content().string(containsString("data-provider-picker-inline")));
    }
    @Test void closureIsBancoOnlyRequiresCsrfAndConfirmedAppointment() throws Exception {
        var req=pending();req.acceptAssignment();
        mvc.perform(post("/requests/"+req.getId()+"/complete").with(user(banco())).with(csrf())).andExpect(flash().attributeExists("errorMessage"));
        TestAppointments.confirm(req);
        mvc.perform(post("/requests/"+req.getId()+"/complete").with(user(banco()))).andExpect(redirectedUrl("/accedi?session_expired"));
        for(var participant:List.of(actor(UserRole.OPT,"OPT-1"),actor(UserRole.OPT,"OPT-2"))) {
            var page=mvc.perform(get("/requests/"+req.getId()).with(user(participant))).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            assertFalse(page.contains("ticket-close-button"));assertFalse(page.contains("id=\"closeCaseModal\""));
            mvc.perform(post("/requests/"+req.getId()+"/complete").with(user(participant)).with(csrf())).andExpect(flash().attributeExists("errorMessage"));
        }
        assertEquals(RequestStatus.IN_PROGRAMMAZIONE,req.getStatus());
        mvc.perform(post("/requests/"+req.getId()+"/complete").with(user(banco())).with(csrf()).param("outcomeNotes","Chiusura definitiva"))
                .andExpect(flash().attributeExists("successMessage"));
        var appointment=req.getAppointment();var events=req.getAssignmentHistory().size();
        for(String action:List.of("assign-provider","revoke-assignment"))
            mvc.perform(post("/requests/"+req.getId()+"/"+action).with(user(banco())).with(csrf()).param("providerOptId","OPT-04").param("reason","Tentativo dopo chiusura"))
                    .andExpect(flash().attributeExists("errorMessage"));
        assertEquals(events,req.getAssignmentHistory().size());assertEquals(appointment.getAppointmentId(),req.getAppointment().getAppointmentId());assertEquals("OPT-2",req.getAssignedProviderOptId());
        for(var participant:List.of(banco(),actor(UserRole.OPT,"OPT-1"),actor(UserRole.OPT,"OPT-2"))) {
            var page=mvc.perform(get("/requests/"+req.getId()).with(user(participant))).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            assertTrue(page.contains("data-stage=\"COMPLETATA\""));assertFalse(page.contains("ticket-close-button"));assertFalse(page.contains("id=\"appointment-editor\""));assertFalse(page.contains("id=\"ticket-management\""));
        }
        assertEquals("Pratica chiusa dal Banco",req.getAssignmentHistory().getLast().getAction());
    }

}
