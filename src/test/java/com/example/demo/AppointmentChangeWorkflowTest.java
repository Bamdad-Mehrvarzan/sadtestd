package com.example.demo;
import com.example.demo.appointments.application.AppointmentService;
import com.example.demo.appointments.domain.*;
import com.example.demo.common.events.RequestWorkflowEvent.Kind;
import com.example.demo.common.security.PicusUserDetails;
import com.example.demo.identity.api.UserRole;
import com.example.demo.notifications.infrastructure.NotificationRepository;
import com.example.demo.requests.domain.*;
import com.example.demo.requests.infrastructure.SpringDataServiceRequestRepository;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
@SpringBootTest @AutoConfigureMockMvc @Transactional
class AppointmentChangeWorkflowTest {
 @Autowired MockMvc mvc;
 @Autowired SpringDataServiceRequestRepository requests;
 @Autowired NotificationRepository notices;
 @Autowired jakarta.persistence.EntityManager em;
 private PicusUserDetails account(UserRole role,String org){return new PicusUserDetails("change-"+org,"",role,org);}
 private PicusUserDetails banco(){return account(UserRole.BANCO,"BANCO");}
 private ServiceRequest booked(){var r=new ServiceRequest("CHANGE-"+UUID.randomUUID(),"OPT-1","MIS-03","Prova");r.startReview();r.assignProvider("OPT-2");r.acceptAssignment();r.confirmAppointment(new Appointment("OPT-2",AppointmentMode.IN_SEDE,Appointment.now().plusDays(3),null,null,"Via Roma 1, Napoli",null));return requests.saveAndFlush(r);}
 private void ask(ServiceRequest r,UserRole role,String org) throws Exception {mvc.perform(post("/requests/"+r.getId()+"/appointment-changes").with(user(account(role,org))).with(csrf()).param("reason","Indisponibilità sopravvenuta").param("alternatives","Venerdì pomeriggio, online")).andExpect(flash().attributeExists("successMessage"));}
 @Test void requesterAndOperatorMayAskAndBancoSeesInlineRequest() throws Exception {
  for(var role:new UserRole[]{UserRole.OPT,UserRole.OPERATORE}){
   var r=booked();var original=r.getAppointment();ask(r,role,role==UserRole.OPT?"OPT-1":"OPT-2");
   assertEquals(original.getAppointmentId(),r.getAppointment().getAppointmentId());assertFalse(r.isReadyToComplete());assertFalse(r.isAssignmentEditable());
   assertThrows(InvalidStateTransitionException.class,()->r.complete(null));
   mvc.perform(get("/requests/"+r.getId()).param("panel","appointment").with(user(banco()))).andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.containsString("Concorda nuova data"))).andExpect(content().string(org.hamcrest.Matchers.containsString("Indisponibilità sopravvenuta")));
   mvc.perform(get("/requests/"+r.getId()).with(user(account(role,r.getPendingAppointmentChange().getRequesterOrganization())))).andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.containsString("Modifica richiesta")));
  }
  assertEquals(2,notices.findAll().stream().filter(n->n.getKind()==Kind.APPOINTMENT_CHANGE_REQUESTED && n.getRecipientKey().equals("ROLE:BANCO")).count());
 }
 @Test void duplicatesAndEmptyReasonsDoNotCreateEvents() throws Exception {
  var r=booked();long before=notices.count();
  mvc.perform(post("/requests/"+r.getId()+"/appointment-changes").with(user(account(UserRole.OPT,"OPT-1"))).with(csrf()).param("reason"," ")).andExpect(flash().attributeExists("errorMessage"));assertNull(r.getPendingAppointmentChange());assertEquals(before,notices.count());
  ask(r,UserRole.OPT,"OPT-1");before=notices.count();
  mvc.perform(post("/requests/"+r.getId()+"/appointment-changes").with(user(account(UserRole.OPT,"OPT-2"))).with(csrf()).param("reason","Altro")).andExpect(flash().attributeExists("errorMessage"));assertEquals(1,r.getAppointmentChanges().size());assertEquals(before,notices.count());
 }
 @Test void bancoDeclinesWithReasonAndBothPartiesAreNotified() throws Exception {
  var r=booked();ask(r,UserRole.OPT,"OPT-1");var original=r.getAppointment();
  mvc.perform(post("/requests/"+r.getId()+"/appointment-changes/decline").with(user(banco())).with(csrf())).andExpect(flash().attributeExists("errorMessage"));assertNotNull(r.getPendingAppointmentChange());
  mvc.perform(post("/requests/"+r.getId()+"/appointment-changes/decline").with(user(banco())).with(csrf()).param("reason","Data già concordata, nessuna alternativa disponibile")).andExpect(flash().attributeExists("successMessage"));
  assertEquals(original.getAppointmentId(),r.getAppointment().getAppointmentId());assertNull(r.getPendingAppointmentChange());assertTrue(r.isReadyToComplete());assertEquals("DECLINED",r.getAppointmentChanges().getFirst().getOutcome());
  assertEquals(2,notices.findAll().stream().filter(n->n.getKind()==Kind.APPOINTMENT_CHANGE_DECLINED).count());
  requests.flush();em.clear();assertEquals("DECLINED",requests.findById(r.getId()).orElseThrow().getAppointmentChanges().getFirst().getOutcome());
 }
 @Test void reschedulingResolvesRequestAndKeepsOriginalSnapshot() throws Exception {
  var r=booked();ask(r,UserRole.OPERATORE,"OPT-2");var original=r.getAppointment();
  mvc.perform(post("/requests/"+r.getId()+"/appointments").with(user(banco())).with(csrf()).param("providerOptId","OPT-2").param("mode","IN_SEDE").param("scheduledAt",Appointment.now().plusDays(5).toString()).param("address","Via Roma 2, Napoli")).andExpect(flash().attributeExists("successMessage"));
  assertNull(r.getPendingAppointmentChange());assertEquals("RESCHEDULED",r.getAppointmentChanges().getFirst().getOutcome());assertFalse(original.isConfirmed());assertEquals(2,r.getAppointments().size());assertTrue(r.isReadyToComplete());
  assertEquals(2,notices.findAll().stream().filter(n->n.getKind()==Kind.APPOINTMENT_UPDATED).count());
  mvc.perform(get("/requests/"+r.getId()).param("panel","history").with(user(banco()))).andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.containsString("Appuntamento riprogrammato")));
 }
 @Test void outsidersAndBancoCannotAskAndPartnersCannotDecline() throws Exception {
  var r=booked();for(var actor:new PicusUserDetails[]{banco(),account(UserRole.OPT,"OPT-3"),account(UserRole.OPERATORE,"OPT-3")})mvc.perform(post("/requests/"+r.getId()+"/appointment-changes").with(user(actor)).with(csrf()).param("reason","Test")).andExpect(redirectedUrl("/requests?denied"));
  assertNull(r.getPendingAppointmentChange());ask(r,UserRole.OPT,"OPT-1");
  mvc.perform(post("/requests/"+r.getId()+"/appointment-changes/decline").with(user(account(UserRole.OPERATORE,"OPT-2"))).with(csrf()).param("reason","No")).andExpect(redirectedUrl("/requests?denied"));assertNotNull(r.getPendingAppointmentChange());
 }
 @Test void csrfAndInvalidReplacementPreservePendingRequest() throws Exception {
  var r=booked();
  mvc.perform(post("/requests/"+r.getId()+"/appointment-changes").with(user(account(UserRole.OPT,"OPT-1"))).param("reason","Test")).andExpect(status().is3xxRedirection());assertNull(r.getPendingAppointmentChange());
  ask(r,UserRole.OPT,"OPT-1");String originalId=r.getAppointment().getAppointmentId();
  mvc.perform(post("/requests/"+r.getId()+"/appointments").with(user(banco())).with(csrf()).param("providerOptId","OPT-2").param("mode","ONLINE").param("scheduledAt",Appointment.now().minusDays(1).toString())).andExpect(flash().attributeExists("errorMessage"));
  requests.flush();em.clear();var saved=requests.findById(r.getId()).orElseThrow();assertNotNull(saved.getPendingAppointmentChange());assertEquals(originalId,saved.getAppointment().getAppointmentId());
  mvc.perform(get("/requests/"+r.getId()).with(user(account(UserRole.OPT,"OPT-1")))).andExpect(status().isOk());
 }
 @Test void closedCasesCannotAskAndCancellationClosesPendingChange() throws Exception {
  var r=booked();r.complete(null);
  mvc.perform(post("/requests/"+r.getId()+"/appointment-changes").with(user(account(UserRole.OPT,"OPT-1"))).with(csrf()).param("reason","Test")).andExpect(flash().attributeExists("errorMessage"));assertTrue(r.getAppointmentChanges().isEmpty());
  var other=booked();ask(other,UserRole.OPT,"OPT-1");other.reject("Servizio non erogato");assertNull(other.getPendingAppointmentChange());assertEquals("CLOSED",other.getAppointmentChanges().getFirst().getOutcome());
 }
 @Test void unexpectedHtmlErrorNeverDisplaysSqlOrStackTrace() throws Exception {
  mvc.perform(get("/error").with(user(banco())).accept(org.springframework.http.MediaType.TEXT_HTML)
   .requestAttr(jakarta.servlet.RequestDispatcher.ERROR_STATUS_CODE,500)
   .requestAttr(jakarta.servlet.RequestDispatcher.ERROR_EXCEPTION,new IllegalStateException("SQL private kind ENUM")))
   .andExpect(status().isInternalServerError())
   .andExpect(content().string(org.hamcrest.Matchers.containsString("Torna alle richieste")))
   .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("SQL private"))))
   .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("Whitelabel"))));
 }

}
