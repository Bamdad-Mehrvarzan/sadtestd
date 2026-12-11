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
import java.nio.file.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.hamcrest.Matchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest @AutoConfigureMockMvc @Transactional
class TicketWorkspaceTest {
    @Autowired MockMvc mvc;
    @Autowired SpringDataServiceRequestRepository requests;
    private PicusUserDetails actor(UserRole role,String organization){return new PicusUserDetails("workspace-test","",role,organization);}
    private PicusUserDetails banco(){return actor(UserRole.BANCO,"BANCO");}
    private ServiceRequest sent(){return requests.saveAndFlush(new ServiceRequest("WORKSPACE-"+UUID.randomUUID(),"OPT-1","MIS-03","Prova navigazione pratica","SINGOLO",1,"Aversa (CE)"));}
    private String page(ServiceRequest request,String panel) throws Exception {return mvc.perform(get("/requests/"+request.getId()).param("panel",panel).with(user(banco()))).andExpect(status().isOk()).andExpect(view().name("requests/detail")).andReturn().getResponse().getContentAsString();}
    private void preview(String name,String html) throws Exception {var directory=System.getProperty("picus.preview.dir");if(directory!=null){Files.createDirectories(Path.of(directory));Files.writeString(Path.of(directory,name),html);}}
    @Test void allFiveSectionsAreDirectlyNavigableAndOnlySelectedPanelIsVisible() throws Exception {
        var request=sent();
        for(var panel:List.of("summary","assignment","appointment","history","actions")) {
            var html=page(request,panel);
            assertTrue(html.contains("data-ticket-workspace"));assertTrue(html.contains("Dettaglio richiesta"));assertTrue(html.contains("Assegnazione erogatore"));assertTrue(html.contains("Attività e storico"));
            assertTrue(html.matches("(?s).*<a(?=[^>]*data-ticket-link=\""+panel+"\")(?=[^>]*aria-current=\"page\")[^>]*>.*"));
            for(var other:List.of("summary","assignment","appointment","history","actions")) {
                String expected=other.equals(panel)?"(?![^>]*hidden)":"(?=[^>]*hidden)";
                assertTrue(html.matches("(?s).*<section(?=[^>]*id=\"case-panel-"+other+"\")"+expected+"[^>]*>.*"),other+" for "+panel);
            }
            int history=html.indexOf("id=\"case-panel-history\""),actions=html.indexOf("id=\"case-panel-actions\""),close=html.indexOf("Chiudi senza erogazione");
            assertTrue(actions>history && close>actions);
            assertTrue(html.indexOf("data-ticket-link=\"actions\"")>html.indexOf("data-ticket-link=\"history\""));
            preview("workspace-"+panel+".html",html);
        }
        mvc.perform(get("/requests/"+request.getId()).param("panel","not-a-panel").with(user(banco()))).andExpect(status().isOk()).andExpect(model().attribute("ticketPanel","summary"));
    }
    @Test void successfulIntakeAndAssignmentErrorsReturnToTheirSectionWithoutLosingForms() throws Exception {
        var request=sent();
        var intake=mvc.perform(post("/requests/"+request.getId()+"/start-review").with(user(banco())).with(csrf())).andExpect(flash().attribute("ticketPanel","assignment")).andReturn();
        mvc.perform(get("/requests/"+request.getId()).flashAttrs(intake.getFlashMap()).with(user(banco()))).andExpect(status().isOk()).andExpect(model().attribute("ticketPanel","assignment"));
        request.assignProvider("OPT-2");request.acceptAssignment();
        var failure=mvc.perform(post("/requests/"+request.getId()+"/assign-provider").with(user(banco())).with(csrf()).param("providerOptId","OPT-04").param("reason"," "))
                .andExpect(flash().attributeExists("errorMessage","providerSelectionOpen")).andReturn();
        mvc.perform(get("/requests/"+request.getId()).flashAttrs(failure.getFlashMap()).with(user(banco()))).andExpect(status().isOk()).andExpect(model().attribute("ticketPanel","assignment"));
        assertEquals("OPT-2",request.getAssignedProviderOptId());
    }
    @Test void historyContainsHorizontalStagesAndRealEventsAndClosedTicketRemainsReadOnly() throws Exception {
        var request=sent();request.startReview();request.assignProvider("OPT-2");request.acceptAssignment();TestAppointments.confirm(request);TestAppointments.confirm(request);request.complete("Chiusura verificata");
        var html=page(request,"history");int panel=html.indexOf("id=\"case-panel-history\""),stages=html.indexOf("aria-label=\"Fasi del ticket\""),events=html.indexOf("aria-label=\"Ultime operazioni in ordine cronologico\"");
        assertTrue(panel>0 && stages>panel && events>stages);assertTrue(html.contains("banco-history-horizontal"));assertTrue(html.contains("Pratica chiusa dal Banco"));assertTrue(html.contains("Appuntamento aggiornato dal Banco"));assertTrue(html.contains("Mostra eventi precedenti e appuntamenti"));
        assertFalse(html.contains("id=\"ticket-management\""));assertFalse(html.contains("id=\"appointment-editor\""));assertFalse(html.contains("ticket-close-button"));preview("workspace-closed-history.html",html);
    }
    @Test void partnersRetainTheirOwnActionsWithoutBancoWorkspaceOrAssignmentHistory() throws Exception {
        var request=sent();request.startReview();request.assignProvider("OPT-2");
        for(var account:List.of(actor(UserRole.OPT,"OPT-1"),actor(UserRole.OPT,"OPT-2"),actor(UserRole.OPERATORE,"OPT-2"))) {
            var html=mvc.perform(get("/requests/"+request.getId()).param("panel","history").with(user(account))).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            assertFalse(html.contains("data-ticket-workspace"));assertFalse(html.contains("id=\"ticket-history\""));assertTrue(html.contains("Avanzamento della richiesta"));
            if(account.getOrganizationId().equals("OPT-2")){assertTrue(html.contains("Accetta incarico"));assertTrue(html.contains("Rifiuta incarico"));}
        }
    }
}
