package com.example.demo;

import com.example.demo.common.security.PicusUserDetails;
import com.example.demo.identity.api.UserRole;
import com.example.demo.requests.domain.*;
import com.example.demo.requests.infrastructure.SpringDataServiceRequestRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.hamcrest.Matchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest @AutoConfigureMockMvc @Transactional
class AppointmentConfirmedStageTest {
    @Autowired MockMvc mvc;
    @Autowired SpringDataServiceRequestRepository requests;
    @Autowired jakarta.persistence.EntityManager em;
    private PicusUserDetails actor(UserRole role,String organization) { return new PicusUserDetails("stage-test","",role,organization); }
    private ServiceRequest accepted() {
        var request=new ServiceRequest("STAGE-"+UUID.randomUUID(),"OPT-1","MIS-03","Prova stato appuntamento");
        request.startReview();request.assignProvider("OPT-2");request.acceptAssignment();return requests.saveAndFlush(request);
    }
    @Test void confirmationHasStableStageAndLabelsAfterPersistenceWithoutChangingTicket() {
        var req=accepted();var id=req.getId();var code=req.getCode();
        assertEquals(RequestStage.IN_PROGRAMMAZIONE,req.getStage());
        assertEquals("Incarico accettato",req.getProgressLabel());assertEquals("In lavorazione",req.getRequesterProgressLabel());
        TestAppointments.confirm(req);requests.flush();em.clear();req=requests.findById(id).orElseThrow();
        assertEquals(id,req.getId());assertEquals(code,req.getCode());assertEquals(RequestStatus.IN_PROGRAMMAZIONE,req.getStatus());
        assertEquals(RequestStage.APPUNTAMENTO_CONFERMATO,req.getStage());
        assertEquals("Appuntamento confermato",req.getProgressLabel());assertEquals("Appuntamento confermato",req.getRequesterProgressLabel());
        assertEquals("badge-status-appuntamento",req.getProgressBadgeClass());assertEquals(req.getProgressBadgeClass(),req.getRequesterProgressBadgeClass());
    }
    @Test void allRolesSeeGreenStageInTheirListsAndTicketDetail() throws Exception {
        var req=accepted();TestAppointments.confirm(req);
        for(var user:List.of(actor(UserRole.BANCO,"BANCO"),actor(UserRole.OPT,"OPT-1"),actor(UserRole.OPT,"OPT-2"),actor(UserRole.OPERATORE,"OPT-2"))) {
            String section=user.getOrganizationId().equals("OPT-2") ? "tasks" : "requests";
            mvc.perform(get("/requests").param("section",section).with(user(user))).andExpect(status().isOk())
                    .andExpect(content().string(matchesPattern("(?s).*<span(?=[^>]*badge-status-appuntamento)(?=[^>]*data-stage=\"APPUNTAMENTO_CONFERMATO\")[^>]*>Appuntamento confermato</span>.*")));
            mvc.perform(get("/requests/"+req.getId()).with(user(user))).andExpect(status().isOk())
                    .andExpect(content().string(containsString("data-stage=\"APPUNTAMENTO_CONFERMATO\"")))
                    .andExpect(content().string(matchesPattern("(?s).*<span[^>]*badge-status-appuntamento[^>]*>Appuntamento confermato</span>.*")))
                    .andExpect(content().string(not(containsString("<strong>In lavorazione:</strong>"))));
        }
        mvc.perform(get("/requests").with(user(actor(UserRole.BANCO,"BANCO")))).andExpect(status().isOk())
                .andExpect(content().string(containsString("<option value=\"APPUNTAMENTO_CONFERMATO\">Appuntamento confermato</option>")));
    }
    @Test void availabilityComparisonExistsOnlyInsideBancoAppointmentModal() throws Exception {
        var req=accepted();
        var html=mvc.perform(get("/requests/"+req.getId()).with(user(actor(UserRole.BANCO,"BANCO"))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertFalse(html.contains("<h2 class=\"h5 mb-0\">Disponibilità per l'appuntamento</h2>"));
        int index=html.indexOf("Preferenze e disponibilità comunicate");assertTrue(index>html.indexOf("id=\"appointment-editor\""));
        assertEquals(index,html.lastIndexOf("Preferenze e disponibilità comunicate"));
        assertTrue(html.contains("Inserisci e conferma l&#39;appuntamento per proseguire."));
    }
    @Test void confirmationLocksAssignmentAndPreservesAppointmentAndHistory() {
        var req=accepted();TestAppointments.confirm(req);var appointment=req.getAppointment();int count=req.getAssignmentHistory().size();
        assertFalse(req.isAssignmentEditable());
        assertThrows(InvalidStateTransitionException.class,()->req.assignProvider("OPT-04","Cambio concordato"));
        assertThrows(InvalidStateTransitionException.class,()->req.revokeAssignment("Revoca concordata"));
        assertEquals("OPT-2",req.getAssignedProviderOptId());assertSame(appointment,req.getAppointment());assertEquals(count,req.getAssignmentHistory().size());
        requests.flush();em.clear();var saved=requests.findById(req.getId()).orElseThrow();assertEquals(RequestStage.APPUNTAMENTO_CONFERMATO,saved.getStage());assertFalse(saved.isAssignmentEditable());
    }

    @Test void finalStatesOverrideConfirmedStageAndAppointmentUpdatesKeepIt() {
        var complete=accepted();TestAppointments.confirm(complete);TestAppointments.confirm(complete);
        assertEquals(RequestStage.APPUNTAMENTO_CONFERMATO,complete.getStage());complete.complete("Servizio erogato");
        assertEquals(RequestStage.COMPLETATA,complete.getStage());assertEquals("Completata",complete.getRequesterProgressLabel());
        var rejected=accepted();TestAppointments.confirm(rejected);rejected.reject("Chiuso senza erogazione");assertEquals(RequestStage.RIFIUTATA,rejected.getStage());
        var cancelled=accepted();TestAppointments.confirm(cancelled);cancelled.cancel("Rinuncia");assertEquals(RequestStage.ANNULLATA,cancelled.getStage());
    }
}
