package com.example.demo;

import com.example.demo.common.security.PicusUserDetails;
import com.example.demo.identity.api.UserRole;
import com.example.demo.requests.domain.*;
import com.example.demo.requests.web.RequestTimelineStep;
import com.example.demo.requests.infrastructure.SpringDataServiceRequestRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import java.nio.file.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.hamcrest.Matchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest @AutoConfigureMockMvc @Transactional
class RequestProgressTimelineTest {
    @Autowired MockMvc mvc;
    @Autowired SpringDataServiceRequestRepository requests;
    private PicusUserDetails actor(UserRole role,String organization) { return new PicusUserDetails("timeline-test","",role,organization); }
    private ServiceRequest request() { return new ServiceRequest("TIMELINE-"+UUID.randomUUID(),"OPT-1","MIS-03","Richiesta di prova","SINGOLO",1,"Aversa (CE)"); }
    private RequestTimelineStep current(ServiceRequest req) {
        var steps=RequestTimelineStep.forRequester(req);
        assertEquals(1,steps.stream().filter(step->step.state().equals("current")).count());
        return steps.stream().filter(step->step.state().equals("current")).findFirst().orElseThrow();
    }
    private void preview(String name,String html) throws Exception {
        String directory=System.getProperty("picus.preview.dir");
        if(directory!=null){Files.createDirectories(Path.of(directory));Files.writeString(Path.of(directory,name),html);}
    }
    @Test void publicTimelineFollowsRealStagesAndDoesNotInventReviewDate() {
        var req=request();assertEquals("INVIATA",current(req).code());
        assertEquals(req.getCreatedAt(),current(req).date());
        req.startReview();assertEquals("IN_PROGRAMMAZIONE",current(req).code());assertNull(current(req).date());
        req.assignProvider("OPT-2");req.acceptAssignment();assertEquals("IN_PROGRAMMAZIONE",current(req).code());
        TestAppointments.confirm(req);assertEquals("APPUNTAMENTO_CONFERMATO",current(req).code());
        assertEquals(req.getAppointment().getConfirmedAt(),current(req).date());
        req.complete("Servizio erogato");assertEquals("COMPLETATA",current(req).code());assertEquals(req.getUpdatedAt(),current(req).date());
    }
    @Test void cancellationAndRefusalDoNotMarkUnrecordedStagesAsCompleted() {
        for(boolean cancelled:List.of(true,false)) {
            var req=request();if(cancelled)req.cancel("Rinuncia");else req.reject("Non erogabile");
            var steps=RequestTimelineStep.forRequester(req);
            assertEquals("skipped",steps.get(1).state());assertEquals("skipped",steps.get(2).state());
            assertEquals(cancelled?"ANNULLATA":"RIFIUTATA",current(req).code());
            assertEquals(req.getUpdatedAt(),current(req).date());
        }
    }
    @Test void requesterSeesLargerFactsAndTimelineWithoutInternalAssignmentInformation() throws Exception {
        var req=request();req.startReview();req.assignProvider("OPT-2");req.declineAssignment("Motivo interno riservato");req=requests.saveAndFlush(req);
        var html=mvc.perform(get("/requests/"+req.getId()).with(user(actor(UserRole.OPT,"OPT-1"))))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Avanzamento della richiesta")))
                .andExpect(content().string(containsString("ticket-fact-measure")))
                .andExpect(content().string(containsString("Caritas")))
                .andExpect(content().string(not(containsString("Monitoraggio pratica"))))
                .andExpect(content().string(not(containsString("<strong class=\"text-dark\">Ruolo:</strong>"))))
                .andExpect(content().string(not(containsString("Motivo interno riservato"))))
                .andExpect(content().string(not(containsString("OPT-2"))))
                .andReturn().getResponse().getContentAsString();
        assertTrue(html.matches("(?s).*<li(?=[^>]*is-current)(?=[^>]*data-step=\"IN_PROGRAMMAZIONE\")(?=[^>]*aria-current=\"step\")[^>]*>.*"));
        preview("timeline-requester.html",html);
    }
    @Test void unreviewedRequesterCanStillCancelAndAssignedProviderCanStillRespond() throws Exception {
        var req=requests.saveAndFlush(request());
        mvc.perform(get("/requests/"+req.getId()).with(user(actor(UserRole.OPT,"OPT-1"))))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Annulla Richiesta")));
        req.startReview();req.assignProvider("OPT-2");
        mvc.perform(get("/requests/"+req.getId()).with(user(actor(UserRole.OPT,"OPT-2"))))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Accetta incarico")))
                .andExpect(content().string(containsString("Rifiuta incarico")))
                .andExpect(content().string(containsString("Avanzamento della richiesta")))
                .andExpect(content().string(not(containsString("Annulla Richiesta"))));
    }
    @Test void confirmedTimelineIsGreenAndBancoRetainsItsFullHistory() throws Exception {
        var req=request();req.startReview();req.assignProvider("OPT-2");req.acceptAssignment();TestAppointments.confirm(req);req=requests.saveAndFlush(req);
        var html=mvc.perform(get("/requests/"+req.getId()).with(user(actor(UserRole.OPT,"OPT-1"))))
                .andExpect(status().isOk()).andExpect(content().string(containsString("data-current-stage=\"APPUNTAMENTO_CONFERMATO\"")))
                .andExpect(content().string(containsString("badge-status-appuntamento")))
                .andReturn().getResponse().getContentAsString();
        preview("timeline-confirmed.html",html);
        mvc.perform(get("/requests/"+req.getId()).with(user(actor(UserRole.BANCO,"BANCO"))))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Storico delle attività")))
                .andExpect(content().string(not(containsString("id=\"request-progress-title\""))));
    }
    @Test void reassignmentReturnsToPublicInProgressWithoutExposingPreviousProvider() {
        var req=request();req.startReview();req.assignProvider("OPT-2");req.acceptAssignment();
        req.revokeAssignment("Motivo interno");assertEquals("IN_PROGRAMMAZIONE",current(req).code());
        assertEquals("upcoming",RequestTimelineStep.forRequester(req).get(2).state());
        var publicText=RequestTimelineStep.forRequester(req).toString();assertFalse(publicText.contains("OPT-2"));assertFalse(publicText.contains("Motivo interno"));
    }
}
