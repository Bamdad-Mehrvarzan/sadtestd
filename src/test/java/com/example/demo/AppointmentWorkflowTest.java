package com.example.demo;

import com.example.demo.appointments.domain.*;
import com.example.demo.common.security.PicusUserDetails;
import com.example.demo.identity.api.UserRole;
import com.example.demo.providers.api.ProvidersApi;
import com.example.demo.catalog.api.CatalogApi;
import com.example.demo.requests.domain.*;
import com.example.demo.requests.infrastructure.SpringDataServiceRequestRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;
import java.nio.file.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.hamcrest.Matchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest @AutoConfigureMockMvc @Transactional
class AppointmentWorkflowTest {
    @Autowired MockMvc mvc;
    @Autowired SpringDataServiceRequestRepository requests;
    @Autowired jakarta.persistence.EntityManager em;
    @Autowired ProvidersApi providers;
    @Autowired CatalogApi catalog;
    @Autowired com.example.demo.providers.infrastructure.ProviderRepository providerRepository;
    private PicusUserDetails actor(UserRole role,String org) { return new PicusUserDetails("appointment-test","",role,org); }
    private PicusUserDetails banco() { return actor(UserRole.BANCO,"BANCO"); }
    private ServiceRequest ticket(boolean accepted) {
        var req=new ServiceRequest("APT-"+UUID.randomUUID(),"OPT-1","MIS-03","Fabbisogno di prova","SINGOLO",1,"Aversa (CE)");
        req.startReview();req.assignProvider("OPT-2");if(accepted)req.acceptAssignment();return requests.saveAndFlush(req);
    }
    private String future() { return Appointment.now().plusDays(3).withSecond(0).withNano(0).toString(); }
    private MockHttpServletRequestBuilder online(ServiceRequest req) {
        return post("/requests/"+req.getId()+"/appointments").with(user(banco())).with(csrf())
                .param("providerOptId",req.getAssignedProviderOptId()).param("mode","ONLINE").param("scheduledAt",future());
    }
    private void preview(String filename,String html) throws Exception {
        String dir=System.getProperty("picus.preview.dir");
        if(dir!=null) { Files.createDirectories(Path.of(dir));Files.writeString(Path.of(dir,filename),html); }
    }
    @Test void requiresAcceptanceAndConfirmedAppointmentBeforeCompletion() throws Exception {
        var req=ticket(false);var count=requests.count();
        mvc.perform(online(req)).andExpect(flash().attributeExists("errorMessage"));
        assertNull(req.getAppointment());
        var pending=mvc.perform(get("/requests/"+req.getId()).with(user(banco()))).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertFalse(pending.contains("ticket-appointment-button"));
        assertFalse(pending.contains("id=\"appointment-editor\""));
        req.acceptAssignment();
        var accepted=mvc.perform(get("/requests/"+req.getId()).with(user(banco()))).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertTrue(accepted.contains("id=\"appointment-editor\""));
        assertFalse(accepted.contains("ticket-complete-button"));
        preview("accepted.html",accepted);
        mvc.perform(post("/requests/"+req.getId()+"/complete").with(user(banco())).with(csrf())).andExpect(flash().attributeExists("errorMessage"));
        assertEquals(RequestStatus.IN_PROGRAMMAZIONE,req.getStatus());
        mvc.perform(online(req)).andExpect(flash().attributeExists("successMessage"));
        assertTrue(req.isReadyToComplete());
        mvc.perform(post("/requests/"+req.getId()+"/complete").with(user(banco())).with(csrf())).andExpect(flash().attributeExists("successMessage"));
        assertEquals(RequestStatus.COMPLETATA,req.getStatus());assertEquals(count,requests.count());
    }
    @Test void onlineTimeAndModePersistWithoutAccessDetailsAndAreVisibleOnlyToParticipants() throws Exception {
        var req=ticket(true);var id=req.getId();var code=req.getCode();
        mvc.perform(online(req).param("address","Da ignorare per Online")).andExpect(flash().attributeExists("successMessage"));
        requests.flush();em.clear();
        var saved=requests.findById(id).orElseThrow();
        assertEquals(code,saved.getCode());assertEquals(AppointmentMode.ONLINE,saved.getAppointment().getMode());
        assertNull(saved.getAppointment().getAddress());assertNull(saved.getAppointment().getPlatform());assertNull(saved.getAppointment().getMeetingUrl());
        for(var user:List.of(actor(UserRole.OPT,"OPT-1"),actor(UserRole.OPT,"OPT-2"),banco())) {
            var html=mvc.perform(get("/requests/"+id).with(user(user))).andExpect(status().isOk())
                    .andExpect(content().string(containsString("Appuntamento confermato")))
                    .andExpect(content().string(containsString("piattaforma e link")))
                    .andExpect(content().string(not(containsString("id=\"appointment-platform\""))))
                    .andExpect(content().string(not(containsString("id=\"appointment-link\""))))
                    .andExpect(content().string(not(containsString("id=\"appointment-address\"")))).andReturn().getResponse().getContentAsString();
            if(user.getOrganizationId().equals("OPT-1")) preview("requester.html",html);
            if(user.getAuthorities().stream().anyMatch(a->a.getAuthority().equals("ROLE_BANCO"))) preview("confirmed.html",html);
        }
        mvc.perform(get("/requests/"+id).with(user(actor(UserRole.OPT,"OPT-3")))).andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("errorMessage"));
    }
    @Test void onlyBancoMayConfirmAndCsrfIsRequired() throws Exception {
        var req=ticket(true);
        for(var role:List.of(UserRole.OPT,UserRole.OPERATORE)) {
            mvc.perform(online(req).with(user(actor(role,"OPT-2")))).andExpect(redirectedUrl("/requests?denied"));
            assertNull(req.getAppointment());
        }
        mvc.perform(post("/requests/"+req.getId()+"/appointments").with(user(banco())).param("mode","ONLINE"))
                .andExpect(status().is3xxRedirection());
        assertNull(req.getAppointment());
    }
    @Test void validationPreservesExistingAppointmentAndReturnsToFilledEditor() throws Exception {
        var req=ticket(true);mvc.perform(online(req)).andExpect(flash().attributeExists("successMessage"));
        var previous=req.getAppointment();int events=req.getAssignmentHistory().size();
        var result=mvc.perform(post("/requests/"+req.getId()+"/appointments").with(user(banco())).with(csrf())
                .param("providerOptId","OPT-2").param("mode","ONLINE").param("scheduledAt","data-non-valida")
                .param("instructions","Nota conservata"))
                .andExpect(flash().attributeExists("errorMessage","appointmentForm","appointmentModalOpen")).andReturn();
        assertSame(previous,req.getAppointment());assertEquals(events,req.getAssignmentHistory().size());
        mvc.perform(get("/requests/"+req.getId()).with(user(banco())).flashAttrs(result.getFlashMap()))
                .andExpect(status().isOk()).andExpect(content().string(containsString("data-appointment-errors=\"true\"")))
                .andExpect(content().string(containsString("Nota conservata")));
    }
    @Test void inPersonDoesNotRequireAddressAndIgnoresInjectedAccessDetails() throws Exception {
        var req=ticket(true);
        mvc.perform(post("/requests/"+req.getId()+"/appointments").with(user(banco())).with(csrf())
                .param("providerOptId","OPT-2").param("mode","IN_SEDE").param("scheduledAt",future())
                .param("platform","Da ignorare").param("meetingUrl","javascript:ignored"))
                .andExpect(flash().attributeExists("successMessage"));
        requests.flush();em.clear();var appointment=requests.findById(req.getId()).orElseThrow().getAppointment();
        assertEquals(AppointmentMode.IN_SEDE,appointment.getMode());assertNull(appointment.getPlatform());assertNull(appointment.getMeetingUrl());
        assertNull(appointment.getAddress());
    }
    @Test void malformedAndPastInputsDoNotCreateAppointments() throws Exception {
        var req=ticket(true);
        for(String date:List.of("", "non-data",Appointment.now().minusDays(1).toString())) {
            mvc.perform(post("/requests/"+req.getId()+"/appointments").with(user(banco())).with(csrf()).param("providerOptId","OPT-2")
                    .param("mode","ONLINE").param("scheduledAt",date).param("platform","Meet").param("meetingUrl","https://example.org/meet"))
                    .andExpect(flash().attributeExists("errorMessage"));
            assertNull(req.getAppointment());
        }
        for(String mode:List.of("", "NON_VALIDA")) {
            mvc.perform(post("/requests/"+req.getId()+"/appointments").with(user(banco())).with(csrf()).param("providerOptId","OPT-2")
                    .param("mode",mode).param("scheduledAt",future()))
                    .andExpect(flash().attributeExists("errorMessage"));
        }
        assertNull(req.getAppointment());
        assertDoesNotThrow(()->new Appointment("OPT-2",AppointmentMode.ONLINE,Appointment.now().plusDays(2),null));
        assertDoesNotThrow(()->new Appointment("OPT-2",AppointmentMode.IN_SEDE,Appointment.now().plusDays(2),null));
        assertThrows(IllegalArgumentException.class,()->new Appointment("OPT-2",AppointmentMode.ONLINE,Appointment.now().plusDays(2),"Meet","javascript:alert(1)",null,null));
    }
    @Test void bancoCannotInjectPlatformLinkOrLocationThroughRequestParameters() throws Exception {
        var req=ticket(true);
        mvc.perform(online(req).param("platform","Piattaforma da ignorare").param("meetingUrl","javascript:alert(1)")
                .param("address","Luogo imposto dal Banco")).andExpect(flash().attributeExists("successMessage"));
        requests.flush();em.clear();var saved=requests.findById(req.getId()).orElseThrow().getAppointment();
        assertNull(saved.getPlatform());assertNull(saved.getMeetingUrl());assertNull(saved.getAddress());
    }
    @Test void legacyAppointmentDetailsRemainAvailableInHistoryAfterRescheduling() throws Exception {
        var req=ticket(true);
        req.confirmAppointment(new Appointment("OPT-2",AppointmentMode.ONLINE,Appointment.now().plusDays(2),"Meet storico","https://example.org/storico",null,null));
        var legacyId=req.getAppointment().getAppointmentId();
        requests.saveAndFlush(req);em.clear();
        mvc.perform(get("/requests/"+req.getId()).with(user(banco()))).andExpect(status().isOk())
                .andExpect(content().string(containsString("https://example.org/storico")))
                .andExpect(content().string(not(containsString("id=\"appointment-link\""))));
        mvc.perform(online(req)).andExpect(flash().attributeExists("successMessage"));
        requests.flush();em.clear();var saved=requests.findById(req.getId()).orElseThrow();
        assertNull(saved.getAppointment().getMeetingUrl());assertEquals(2,saved.getAppointments().size());
        var legacy=saved.getAppointments().stream().filter(a->a.getAppointmentId().equals(legacyId)).findFirst().orElseThrow();
        assertEquals("https://example.org/storico",legacy.getMeetingUrl());assertEquals("Meet storico",legacy.getPlatform());assertFalse(legacy.isConfirmed());
    }
    @Test void appointmentCanBeUpdatedUntilClosureAndAssignmentRemainsLocked() throws Exception {
        var req=ticket(true);mvc.perform(online(req)).andExpect(flash().attributeExists("successMessage"));var first=req.getAppointment();
        mvc.perform(online(req).param("instructions","Nuove indicazioni")).andExpect(flash().attributeExists("successMessage"));
        assertFalse(first.isConfirmed());assertEquals(2,req.getAppointments().size());var active=req.getAppointment();
        mvc.perform(post("/requests/"+req.getId()+"/assign-provider").with(user(banco())).with(csrf()).param("providerOptId","OPT-04").param("reason","Cambio concordato"))
                .andExpect(flash().attributeExists("errorMessage"));
        mvc.perform(post("/requests/"+req.getId()+"/revoke-assignment").with(user(banco())).with(csrf()).param("reason","Revoca concordata"))
                .andExpect(flash().attributeExists("errorMessage"));
        assertEquals(active.getAppointmentId(),req.getAppointment().getAppointmentId());assertEquals("OPT-2",req.getAssignedProviderOptId());
        mvc.perform(post("/requests/"+req.getId()+"/complete").with(user(banco())).with(csrf()).param("outcomeNotes","Pratica chiusa"))
                .andExpect(flash().attributeExists("successMessage"));
        mvc.perform(online(req).param("instructions","Modifica dopo chiusura")).andExpect(flash().attributeExists("errorMessage"));
        assertEquals(active.getAppointmentId(),req.getAppointment().getAppointmentId());assertEquals(2,req.getAppointments().size());
        requests.flush();em.clear();var saved=requests.findById(req.getId()).orElseThrow();assertEquals(RequestStatus.COMPLETATA,saved.getStatus());assertFalse(saved.isAppointmentEditable());assertFalse(saved.isAssignmentEditable());
    }

    @Test void savedRemindersArePrivateAndDoNotPrefillBancoAppointments() throws Exception {
        var req=ticket(true);
        mvc.perform(post("/requests/organizations/OPT-2/appointment-settings").with(user(actor(UserRole.OPT,"OPT-2"))).with(csrf())
                .param("measureCode","MIS-03").param("onlineAvailable","true").param("platform","Private Teams")
                .param("meetingUrl","https://example.org/private-reminder"))
                .andExpect(flash().attributeExists("successMessage"));
        requests.flush();em.clear();
        var saved=providerRepository.findByOptId("OPT-2").getFirst().getAppointmentSettings().get("MIS-03");
        assertTrue(saved.isOnlineAvailable());assertFalse(saved.isInPersonAvailable());
        mvc.perform(get("/requests?section=services").with(user(actor(UserRole.OPT,"OPT-2"))))
                .andExpect(status().isOk()).andExpect(content().string(containsString("https://example.org/private-reminder")));
        mvc.perform(get("/requests?section=services").with(user(actor(UserRole.OPT,"OPT-1"))))
                .andExpect(status().isOk()).andExpect(content().string(not(containsString("https://example.org/private-reminder"))));
        mvc.perform(get("/requests/"+req.getId()).with(user(banco()))).andExpect(status().isOk())
                .andExpect(content().string(not(containsString("Private Teams"))))
                .andExpect(content().string(not(containsString("https://example.org/private-reminder"))))
                .andExpect(model().attribute("appointmentOnlineAvailable",true))
                .andExpect(model().attribute("appointmentInPersonAvailable",true));
        mvc.perform(get("/requests?section=organizations").with(user(banco()))).andExpect(status().isOk())
                .andExpect(model().attributeDoesNotExist("providerAppointmentSettings"))
                .andExpect(content().string(not(containsString("https://example.org/private-reminder"))))
                .andExpect(content().string(not(containsString("/appointment-settings"))));
        mvc.perform(post("/requests/"+req.getId()+"/appointments").with(user(banco())).with(csrf()).param("providerOptId","OPT-2")
                .param("mode","IN_SEDE").param("scheduledAt",future()).param("address","Via di prova 1, Salerno"))
                .andExpect(flash().attributeExists("successMessage"));
        assertEquals(AppointmentMode.IN_SEDE,requests.findById(req.getId()).orElseThrow().getAppointment().getMode());
    }
    @Test void newMeasureAssociatesProvidersWithoutWritingTheirPrivateReminders() throws Exception {
        var previous=providers.findAllProviders().stream().filter(p->p.optId().equals("OPT-2")).findFirst().orElseThrow().supportedMeasures();
        mvc.perform(post("/requests/catalog/create").with(user(banco())).with(csrf()).param("code","MIS-APT-NEW").param("title","Servizio con appuntamento")
                .param("active","true").param("providerOptIds","OPT-2","OPT-04").param("onlineAvailable","true")
                .param("platform","Meet").param("meetingUrl","https://example.org/appuntamenti"))
                .andExpect(flash().attributeExists("successMessage"));
        assertTrue(catalog.findByCode("MIS-APT-NEW").isPresent());
        assertEquals(2,providers.findByMeasure("MIS-APT-NEW").size());
        assertFalse(providerRepository.findByOptId("OPT-2").getFirst().getAppointmentSettings().containsKey("MIS-APT-NEW"));
        assertTrue(providers.findAllProviders().stream().filter(p->p.optId().equals("OPT-2")).findFirst().orElseThrow().supportedMeasures().containsAll(previous));
        mvc.perform(post("/requests/organizations/OPT-1/services").with(user(banco())).with(csrf()).param("measureCode","MIS-APT-NEW"))
                .andExpect(flash().attributeExists("successMessage"));
        assertEquals(3,providers.findByMeasure("MIS-APT-NEW").size());
    }
    @Test void privateRemindersAllowSelfServiceButDenyBancoAndOtherOrganizations() throws Exception {
        for(var unauthorized:List.of(actor(UserRole.OPT,"OPT-1"),banco())) {
            mvc.perform(post("/requests/organizations/OPT-2/appointment-settings").with(user(unauthorized)).with(csrf())
                    .param("measureCode","MIS-03").param("onlineAvailable","true"))
                    .andExpect(redirectedUrl("/requests?denied"));
        }
        mvc.perform(post("/requests/organizations/OPT-2/appointment-settings").with(user(actor(UserRole.OPT,"OPT-2"))).with(csrf())
                .param("measureCode","MIS-03").param("inPersonAvailable","true"))
                .andExpect(flash().attributeExists("successMessage"));
        mvc.perform(get("/requests?section=services").with(user(actor(UserRole.OPT,"OPT-2")))).andExpect(status().isOk())
                .andExpect(content().string(containsString("Promemoria riservati per gli appuntamenti")));
        mvc.perform(post("/requests/organizations/OPT-2/appointment-settings").with(user(actor(UserRole.OPT,"OPT-2"))).with(csrf())
                .param("measureCode","MIS-10").param("inPersonAvailable","true"))
                .andExpect(flash().attributeExists("errorMessage"));
        assertTrue(providers.findByMeasure("MIS-10").stream().noneMatch(p->p.optId().equals("OPT-2")));
        mvc.perform(post("/requests/organizations/OPT-1/services").with(user(actor(UserRole.OPT,"OPT-2"))).with(csrf())
                .param("measureCode","MIS-03")).andExpect(redirectedUrl("/requests?denied"));
        var html=mvc.perform(get("/requests?section=organizations").with(user(banco()))).andExpect(status().isOk())
                .andExpect(content().string(containsString("Associa misura"))).andReturn().getResponse().getContentAsString();
        preview("organizations.html",html);
    }
    @Test void perTicketAvailabilityCanOverrideSavedModesAndStillConstrainsBanco() throws Exception {
        var req=ticket(false);
        mvc.perform(post("/requests/organizations/OPT-2/appointment-settings").with(user(actor(UserRole.OPT,"OPT-2"))).with(csrf())
                .param("measureCode","MIS-03").param("onlineAvailable","true"))
                .andExpect(flash().attributeExists("successMessage"));
        mvc.perform(get("/requests/"+req.getId()).with(user(actor(UserRole.OPT,"OPT-2")))).andExpect(status().isOk())
                .andExpect(content().string(not(matchesPattern("(?s).*<input(?=[^>]*id=\"provider-mode-IN_SEDE\")(?=[^>]*disabled)[^>]*>.*"))));
        mvc.perform(post("/requests/"+req.getId()+"/accept-assignment").with(user(actor(UserRole.OPT,"OPT-2"))).with(csrf())
                .param("appointmentModes","IN_SEDE")).andExpect(flash().attributeExists("successMessage"));
        mvc.perform(get("/requests/"+req.getId()).with(user(banco()))).andExpect(status().isOk())
                .andExpect(model().attribute("appointmentOnlineAvailable",false))
                .andExpect(model().attribute("appointmentInPersonAvailable",true));
        mvc.perform(online(req)).andExpect(flash().attributeExists("errorMessage"));
        assertNull(req.getAppointment());
        mvc.perform(post("/requests/"+req.getId()+"/appointments").with(user(banco())).with(csrf()).param("providerOptId","OPT-2")
                .param("mode","IN_SEDE").param("scheduledAt",future()).param("address","Via scelta per questo ticket"))
                .andExpect(flash().attributeExists("successMessage"));
    }
    @Test void independentOperatorCanSaveOwnRemindersAndServiceLayerEnforcesPrivacy() throws Exception {
        for(var authorized:List.of(actor(UserRole.OPT,"OPT-2"),actor(UserRole.OPERATORE,"OPT-2"))) {
            mvc.perform(post("/requests/organizations/OPT-2/appointment-settings").with(user(authorized)).with(csrf())
                    .param("measureCode","MIS-03").param("inPersonAvailable","true").param("address","Sede riservata"))
                    .andExpect(flash().attributeExists("successMessage"));
            var context=org.springframework.security.core.context.SecurityContextHolder.createEmptyContext();
            context.setAuthentication(org.springframework.security.authentication.UsernamePasswordAuthenticationToken.authenticated(authorized,"",authorized.getAuthorities()));
            org.springframework.security.core.context.SecurityContextHolder.setContext(context);
            try { assertEquals("Sede riservata",providers.getAppointmentSettings("OPT-2").get("MIS-03").getAddress()); }
            finally { org.springframework.security.core.context.SecurityContextHolder.clearContext(); }
        }
        for(var unauthorized:List.of(banco(),actor(UserRole.OPT,"OPT-1"),actor(UserRole.OPERATORE,"OPT-1"))) {
            var context=org.springframework.security.core.context.SecurityContextHolder.createEmptyContext();
            context.setAuthentication(org.springframework.security.authentication.UsernamePasswordAuthenticationToken.authenticated(unauthorized,"",unauthorized.getAuthorities()));
            org.springframework.security.core.context.SecurityContextHolder.setContext(context);
            try {
                assertThrows(org.springframework.security.access.AccessDeniedException.class,()->providers.getAppointmentSettings("OPT-2"));
                assertThrows(org.springframework.security.access.AccessDeniedException.class,()->providers.updateAppointmentSettings("OPT-2","MIS-03",AppointmentSettings.defaults()));
            } finally { org.springframework.security.core.context.SecurityContextHolder.clearContext(); }
        }
    }
    @Test void completedAndRejectedTicketsCannotReceiveNewAppointments() throws Exception {
        var req=ticket(true);TestAppointments.confirm(req);req.complete("Servizio erogato");
        mvc.perform(online(req)).andExpect(flash().attributeExists("errorMessage"));assertEquals(1,req.getAppointments().size());
        var rejected=ticket(true);TestAppointments.confirm(rejected);rejected.reject("Chiusura");
        assertNull(rejected.getAppointment());assertFalse(rejected.isReadyToComplete());
        mvc.perform(online(rejected)).andExpect(flash().attributeExists("errorMessage"));
    }
}
