package com.example.demo;

import com.example.demo.appointments.domain.*;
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
import java.time.DayOfWeek;
import java.util.*;
import java.nio.file.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.hamcrest.Matchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest @AutoConfigureMockMvc @Transactional
class AppointmentAvailabilityWorkflowTest {
    @Autowired MockMvc mvc;
    @Autowired SpringDataServiceRequestRepository requests;
    @Autowired jakarta.persistence.EntityManager em;
    private PicusUserDetails actor(UserRole role,String org) { return new PicusUserDetails("availability-test","",role,org); }
    private PicusUserDetails banco() { return actor(UserRole.BANCO,"BANCO"); }
    private AppointmentAvailability preferences() {
        return AppointmentAvailability.of(List.of("MONDAY","TUESDAY"),List.of("MATTINA","POMERIGGIO"),List.of("ONLINE","IN_SEDE"));
    }
    private ServiceRequest pending() {
        var req=new ServiceRequest("AVAIL-"+UUID.randomUUID(),"OPT-1","MIS-03","Prova disponibilità","SINGOLO",1,"Aversa (CE)");
        req.setRequesterAppointmentPreferences(preferences());req.startReview();req.assignProvider("OPT-2");return requests.saveAndFlush(req);
    }
    private void preview(String name,String html) throws Exception {
        String directory=System.getProperty("picus.preview.dir");
        if(directory != null) { Files.createDirectories(Path.of(directory));Files.writeString(Path.of(directory,name),html); }
    }
    @Test void requestFormHasAllMultipleChoiceOptionsBelowMunicipality() throws Exception {
        var html=mvc.perform(get("/requests/new").with(user(actor(UserRole.OPT,"OPT-1"))))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Preferenze per l'appuntamento")))
                .andExpect(content().string(containsString("Domenica"))).andExpect(content().string(containsString("Sera")))
                .andReturn().getResponse().getContentAsString();
        assertTrue(html.indexOf("originMunicipalityInput")<html.indexOf("request-appointment-preferences"));
        assertTrue(html.indexOf("request-appointment-preferences")<html.indexOf("Descrizione Fabbisogno"));
        for(var day:DayOfWeek.values()) assertTrue(html.contains("value=\""+day.name()+"\""));
        preview("preferences-create.html",html);
    }
    @Test void requesterPreferencesPersistWithOriginalOrganizationAndAreVisibleToBanco() throws Exception {
        var result=mvc.perform(post("/requests").param("assistedPhone","3331234567").with(user(actor(UserRole.OPT,"OPT-1"))).with(csrf())
                .param("optId","OPT-2").param("measureCode","MIS-03").param("originMunicipality","Aversa (CE)")
                .param("appointmentDays","MONDAY","TUESDAY","MONDAY").param("appointmentTimeBands","MATTINA","POMERIGGIO")
                .param("appointmentModes","ONLINE","IN_SEDE"))
                .andExpect(flash().attributeExists("successMessage")).andReturn();
        Long id=Long.valueOf(result.getResponse().getRedirectedUrl().replace("/requests/",""));
        requests.flush();em.clear();var saved=requests.findById(id).orElseThrow();
        assertEquals("OPT-1",saved.getOptId());assertEquals(List.of(DayOfWeek.MONDAY,DayOfWeek.TUESDAY),saved.getRequesterAppointmentPreferences().getDays());
        assertEquals(2,saved.getRequesterAppointmentPreferences().getTimeBands().size());
        mvc.perform(get("/requests/"+id).with(user(banco()))).andExpect(status().isOk())
                .andExpect(content().string(containsString("Lunedì, Martedì"))).andExpect(content().string(containsString("Mattina, Pomeriggio")));
    }
    @Test void providerSubmitsOwnAvailabilityOnlyWhenAcceptingAndBancoGetsComparisonInModal() throws Exception {
        var req=pending();var id=req.getId();var code=req.getCode();
        var before=mvc.perform(get("/requests/"+id).with(user(actor(UserRole.OPT,"OPT-2"))))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Disponibilità per questo incarico")))
                .andReturn().getResponse().getContentAsString();
        preview("preferences-provider.html",before);
        mvc.perform(post("/requests/"+id+"/accept-assignment").with(user(actor(UserRole.OPT,"OPT-2"))).with(csrf())
                .param("appointmentDays","TUESDAY","THURSDAY").param("appointmentTimeBands","POMERIGGIO","SERA").param("appointmentModes","ONLINE"))
                .andExpect(flash().attributeExists("successMessage"));
        requests.flush();em.clear();req=requests.findById(id).orElseThrow();
        assertEquals(code,req.getCode());assertEquals(AssignmentStatus.ACCETTATO,req.getAssignmentStatus());
        assertEquals(List.of(DayOfWeek.TUESDAY,DayOfWeek.THURSDAY),req.getProviderAppointmentAvailability().getDays());
        assertEquals(List.of(DayOfWeek.TUESDAY),req.getCommonAppointmentAvailability().getDays());
        assertEquals(List.of(AppointmentTimeBand.POMERIGGIO),req.getCommonAppointmentAvailability().getTimeBands());
        assertEquals(List.of(AppointmentMode.ONLINE),req.getCommonAppointmentAvailability().getModes());
        assertFalse(req.isAppointmentAvailabilityConflict());
        assertTrue(req.getAssignmentHistory().stream().anyMatch(e->e.getNotes()!=null && e.getNotes().contains("Martedì, Giovedì")));
        var html=mvc.perform(get("/requests/"+id).with(user(banco()))).andExpect(status().isOk())
                .andExpect(content().string(containsString("Preferenze e disponibilità comunicate")))
                .andExpect(content().string(containsString("Martedì, Giovedì"))).andReturn().getResponse().getContentAsString();
        assertTrue(html.matches("(?s).*<input(?=[^>]*id=\"appointment-in-person\")(?=[^>]*disabled)[^>]*>.*"));
        assertTrue(html.matches("(?s).*<input(?=[^>]*id=\"appointment-online\")(?=[^>]*checked)[^>]*>.*"));
        preview("preferences-banco.html",html);
    }
    @Test void unrelatedOrganizationsAndRequesterCannotSubmitProviderAvailability() throws Exception {
        var req=pending();
        for(String organization:List.of("OPT-1","OPT-04")) {
            mvc.perform(post("/requests/"+req.getId()+"/accept-assignment").with(user(actor(UserRole.OPT,organization))).with(csrf())
                    .param("appointmentDays","MONDAY").param("appointmentModes","ONLINE"))
                    .andExpect(flash().attributeExists("errorMessage"));
            assertEquals(AssignmentStatus.IN_ATTESA,req.getAssignmentStatus());
            assertTrue(req.getProviderAppointmentAvailability().isUnspecified());
        }
    }
    @Test void invalidRequestOptionsCannotCreateTicketAndFormRetainsValidSelections() throws Exception {
        long count=requests.count();
        var html=mvc.perform(post("/requests").param("assistedPhone","3331234567").with(user(actor(UserRole.OPT,"OPT-1"))).with(csrf())
                .param("measureCode","MIS-03").param("appointmentDays","MONDAY","INVALID").param("appointmentTimeBands","MATTINA"))
                .andExpect(status().isOk()).andExpect(model().attributeExists("errorMessage"))
                .andReturn().getResponse().getContentAsString();
        assertEquals(count,requests.count());
        assertTrue(html.matches("(?s).*<input(?=[^>]*id=\"requester-day-MONDAY\")(?=[^>]*checked)[^>]*>.*"));
    }
    @Test void invalidAcceptanceDoesNotMutateStatusAndRetainsSelections() throws Exception {
        var req=pending();int historySize=req.getAssignmentHistory().size();
        var result=mvc.perform(post("/requests/"+req.getId()+"/accept-assignment").with(user(actor(UserRole.OPT,"OPT-2"))).with(csrf())
                .param("appointmentDays","MONDAY").param("appointmentTimeBands","INVALID"))
                .andExpect(flash().attributeExists("errorMessage","providerAvailabilityForm")).andReturn();
        assertEquals(AssignmentStatus.IN_ATTESA,req.getAssignmentStatus());assertEquals(historySize,req.getAssignmentHistory().size());
        var html=mvc.perform(get("/requests/"+req.getId()).with(user(actor(UserRole.OPT,"OPT-2"))).flashAttrs(result.getFlashMap()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertTrue(html.matches("(?s).*<input(?=[^>]*id=\"provider-day-MONDAY\")(?=[^>]*checked)[^>]*>.*"));
    }
    @Test void conflictingPreferencesAreExplainedAndDoNotInventACommonChoice() throws Exception {
        var req=pending();req.acceptAssignment(AppointmentAvailability.of(List.of("SUNDAY"),List.of("SERA"),List.of("ONLINE")));
        assertTrue(req.isAppointmentAvailabilityConflict());assertTrue(req.getCommonAppointmentAvailability().getDays().isEmpty());
        mvc.perform(get("/requests/"+req.getId()).with(user(banco()))).andExpect(status().isOk())
                .andExpect(content().string(containsString("Concorda un'alternativa")));
    }
    @Test void providerAvailabilityIsClearedOnReassignmentButRemainsInHistory() throws Exception {
        var req=pending();req.acceptAssignment(AppointmentAvailability.of(List.of("TUESDAY"),List.of("MATTINA"),List.of("ONLINE")));
        req.assignProvider("OPT-04","Cambio concordato");
        assertTrue(req.getProviderAppointmentAvailability().isUnspecified());
        assertEquals(List.of(DayOfWeek.MONDAY,DayOfWeek.TUESDAY),req.getRequesterAppointmentPreferences().getDays());
        assertTrue(req.getAssignmentHistory().stream().anyMatch(e->e.getNotes()!=null && e.getNotes().contains("Martedì")));
        req.acceptAssignment(preferences());req.revokeAssignment("Nuova indisponibilità");
        requests.flush();em.clear();req=requests.findById(req.getId()).orElseThrow();assertTrue(req.getProviderAppointmentAvailability().isUnspecified());
    }
    @Test void confirmedAppointmentMustRespectProviderDeclaredModeAndStillBelongsToBanco() throws Exception {
        var req=pending();req.acceptAssignment(AppointmentAvailability.of(List.of("TUESDAY"),List.of("POMERIGGIO"),List.of("ONLINE")));
        mvc.perform(get("/requests/"+req.getId()).param("panel","appointment").with(user(banco())))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("l’erogatore non ha indicato questa disponibilità.")))
                .andExpect(content().string(containsString("data-appointment-mode-feedback")))
                .andExpect(content().string(matchesPattern("(?s).*<label(?=[^>]*for=\"appointment-in-person\")(?=[^>]*data-unavailable-reason)(?=[^>]*tabindex=\"0\")(?=[^>]*aria-disabled=\"true\")[^>]*>.*")))
                .andExpect(content().string(matchesPattern("(?s).*<input(?=[^>]*id=\"appointment-in-person\")(?=[^>]*disabled)[^>]*>.*")));
        mvc.perform(post("/requests/"+req.getId()+"/appointments").with(user(banco())).with(csrf()).param("providerOptId","OPT-2")
                .param("mode","IN_SEDE").param("scheduledAt",Appointment.now().plusDays(3).toString()).param("address","Via di prova, Salerno"))
                .andExpect(flash().attributeExists("errorMessage"));
        assertNull(req.getAppointment());
        mvc.perform(post("/requests/"+req.getId()+"/appointments").with(user(banco())).with(csrf()).param("providerOptId","OPT-2")
                .param("mode","ONLINE").param("scheduledAt",Appointment.now().plusDays(3).toString())
                .param("platform","Meet").param("meetingUrl","https://example.org/appuntamento"))
                .andExpect(flash().attributeExists("successMessage"));
        assertNotNull(req.getAppointment());
    }
    @Test void requesterPreferredModeIsSuggestedWhenProviderCanOfferBoth() throws Exception {
        var req=new ServiceRequest("MODE-AVAIL-"+UUID.randomUUID(),"OPT-1","MIS-03","");
        req.setRequesterAppointmentPreferences(AppointmentAvailability.of(List.of("MONDAY"),List.of("MATTINA"),List.of("ONLINE")));
        req.startReview();req.assignProvider("OPT-2");
        req.acceptAssignment(AppointmentAvailability.of(List.of("MONDAY"),List.of("MATTINA"),List.of("ONLINE","IN_SEDE")));
        req=requests.saveAndFlush(req);
        mvc.perform(get("/requests/"+req.getId()).with(user(banco()))).andExpect(status().isOk())
                .andExpect(model().attribute("appointmentForm",hasProperty("mode",is("ONLINE"))));
    }
    @Test void oldTicketsAndUnspecifiedSelectionsRemainCompatible() throws Exception {
        var req=new ServiceRequest("OLD-AVAIL-"+UUID.randomUUID(),"OPT-1","MIS-03","");
        req.startReview();req.assignProvider("OPT-2");req=requests.saveAndFlush(req);
        mvc.perform(post("/requests/"+req.getId()+"/accept-assignment").with(user(actor(UserRole.OPERATORE,"OPT-2"))).with(csrf()))
                .andExpect(flash().attributeExists("successMessage"));
        requests.flush();em.clear();req=requests.findById(req.getId()).orElseThrow();
        assertTrue(req.getRequesterAppointmentPreferences().isUnspecified());assertTrue(req.getProviderAppointmentAvailability().isUnspecified());
        mvc.perform(get("/requests/"+req.getId()).with(user(banco()))).andExpect(status().isOk())
                .andExpect(content().string(containsString("Da concordare")));
    }
}
