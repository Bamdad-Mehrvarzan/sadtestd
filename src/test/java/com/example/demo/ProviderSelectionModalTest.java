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
class ProviderSelectionModalTest {
    @Autowired MockMvc mvc;
    @Autowired SpringDataServiceRequestRepository requests;
    private PicusUserDetails banco(){return new PicusUserDetails("picker-test","",UserRole.BANCO,"BANCO");}
    private ServiceRequest request(){var req=new ServiceRequest("PICKER-"+UUID.randomUUID(),"OPT-1","MIS-03","Prova selezione","SINGOLO",1,"Aversa (CE)");req.startReview();return requests.saveAndFlush(req);}
    @Test void selectionIsInsideAssignmentPanelWithoutModal() throws Exception {
        var req=request();
        var html=mvc.perform(get("/requests/"+req.getId()).with(user(banco()))).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertTrue(html.indexOf("id=\"ticket-management\"")>html.indexOf("id=\"case-panel-assignment\""));
        assertTrue(html.indexOf("id=\"ticket-management\"")<html.indexOf("id=\"case-panel-appointment\""));
        assertFalse(html.contains("data-provider-picker-modal"));
        assertFalse(html.contains("data-bs-target=\"#ticket-management\""));
        assertTrue(html.matches("(?s).*<a(?=[^>]*data-ticket-link=\"assignment\")[^>]*>Assegna erogatore</a>.*"));
        assertTrue(html.contains("provider-picker-tools"));assertTrue(html.contains("provider-map-area"));assertTrue(html.contains("ticket-provider-list"));
        assertTrue(html.indexOf("class=\"geo-town-search\"")>html.indexOf("id=\"ticket-management\""));
    }
    @Test void completionSectionAndButtonAreAbsentBeforeAndAfterBooking() throws Exception {
        var req=request();req.assignProvider("OPT-2");req.acceptAssignment();
        for(boolean booked:List.of(false,true)) {
            if(booked)TestAppointments.confirm(req);
            var html=mvc.perform(get("/requests/"+req.getId()).with(user(banco()))).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            assertFalse(html.contains("ticket-completion-callout"));assertFalse(html.contains("ticket-complete-button"));
            assertFalse(html.contains("id=\"completionForm\""));
            assertTrue(html.contains("Completamento</span>"));
        }
    }
    @Test void invalidChangeReturnsToInlineSelectionAndKeepsReasonWithoutChangingAssignment() throws Exception {
        var req=request();req.assignProvider("OPT-2");req.acceptAssignment();String reason="Note".repeat(300);int history=req.getAssignmentHistory().size();
        var result=mvc.perform(post("/requests/"+req.getId()+"/assign-provider").with(user(banco())).with(csrf()).param("providerOptId","OPT-04").param("reason",reason))
                .andExpect(flash().attributeExists("errorMessage","providerSelectionOpen","selectedProviderOptId","providerChangeReason")).andReturn();
        assertEquals("OPT-2",req.getAssignedProviderOptId());assertEquals(history,req.getAssignmentHistory().size());
        mvc.perform(get("/requests/"+req.getId()).with(user(banco())).flashAttrs(result.getFlashMap())).andExpect(status().isOk())
                .andExpect(content().string(containsString(reason)))
                .andExpect(model().attribute("ticketPanel","assignment"))
                .andExpect(content().string(containsString("data-provider-picker-inline")));
    }
}
