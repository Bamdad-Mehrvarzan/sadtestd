package com.example.demo;

import com.example.demo.common.security.PicusUserDetails;
import com.example.demo.identity.api.UserRole;
import com.example.demo.requests.application.RequestService;
import com.example.demo.requests.domain.*;
import com.example.demo.requests.infrastructure.SpringDataServiceRequestRepository;
import com.example.demo.notifications.infrastructure.NotificationRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
import static org.hamcrest.Matchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest @AutoConfigureMockMvc @Transactional
class AssistedContactWorkflowTest {
 @Autowired MockMvc mvc;
 @Autowired SpringDataServiceRequestRepository requests;
 @Autowired NotificationRepository notices;
 @Autowired RequestService workflow;
 @Autowired jakarta.persistence.EntityManager em;
 private PicusUserDetails account(UserRole role,String org){return new PicusUserDetails("contact-"+org,"",role,org);}
 private MockHttpServletRequestBuilder create(){return post("/requests").with(user(account(UserRole.OPT,"OPT-1"))).with(csrf()).param("measureCode","MIS-03").param("originMunicipality","Napoli").param("description","Fabbisogno senza recapiti");}
 private ServiceRequest submit(String phone,String email) throws Exception {
  var result=mvc.perform(create().param("assistedPhone",phone).param("assistedEmail",email)).andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("successMessage")).andReturn();
  Long id=Long.valueOf(result.getResponse().getRedirectedUrl().substring("/requests/".length()));requests.flush();em.clear();return requests.findById(id).orElseThrow();
 }
 @Test void newFormShowsTwoFieldsAndAtLeastOneRequirement() throws Exception {
  mvc.perform(get("/requests/new").with(user(account(UserRole.OPT,"OPT-1"))))
   .andExpect(status().isOk()).andExpect(content().string(containsString("id=\"assistedPhone\"")))
   .andExpect(content().string(containsString("id=\"assistedEmail\""))).andExpect(content().string(containsString("Compila almeno uno")));
 }
 @Test void missingOrWhitespaceContactsAreRejectedWithoutSavingOrNotifying() throws Exception {
  long count=requests.count(),messages=notices.count();
  for(String blank:new String[]{"","  "}) mvc.perform(create().param("assistedPhone",blank).param("assistedEmail",blank))
   .andExpect(status().isOk()).andExpect(view().name("requests/create")).andExpect(model().attributeHasFieldErrors("form","contactValid"));
  assertEquals(count,requests.count());assertEquals(messages,notices.count());
 }
 @Test void phoneOnlyEmailOnlyAndBothPersistWithWhitespaceTrimmed() throws Exception {
  var phone=submit(" +39 333 1234567 "," ");assertEquals("+39 333 1234567",phone.getAssistedPhone());assertNull(phone.getAssistedEmail());
  var email=submit(" "," assistito@example.org ");assertNull(email.getAssistedPhone());assertEquals("assistito@example.org",email.getAssistedEmail());
  var both=submit("3331234567","assistito@example.org");assertNotNull(both.getAssistedPhone());assertNotNull(both.getAssistedEmail());
  assertEquals("OPT-1",both.getOptId());assertEquals("Fabbisogno senza recapiti",both.getDescription());
 }
 @Test void invalidProvidedContactBlocksSubmissionEvenWhenOtherContactIsValid() throws Exception {
  long count=requests.count();
  for(String phone:new String[]{"abc1234","123","1234567890123456","+39 "+"1".repeat(40)})
   mvc.perform(create().param("assistedPhone",phone).param("assistedEmail","valid@example.org")).andExpect(model().attributeHasFieldErrors("form","contactValid"));
  for(String email:new String[]{"non-email","a@b","a b@example.org","a".repeat(255)+"@example.org"})
   mvc.perform(create().param("assistedPhone","3331234567").param("assistedEmail",email)).andExpect(model().attributeHasFieldErrors("form","contactValid"));
  assertEquals(count,requests.count());
 }
 @Test void contactVisibleInTicketToBancoRequesterAndAssignedOperatorOnly() throws Exception {
  var r=submit("3331234567","assistito-private@example.org");r.startReview();r.assignProvider("OPT-2");requests.flush();
  for(var actor:new PicusUserDetails[]{account(UserRole.BANCO,"BANCO"),account(UserRole.OPT,"OPT-1"),account(UserRole.OPT,"OPT-2"),account(UserRole.OPERATORE,"OPT-2")})
   mvc.perform(get("/requests/"+r.getId()).with(user(actor))).andExpect(status().isOk()).andExpect(content().string(containsString("mailto:assistito-private@example.org"))).andExpect(content().string(containsString("tel:3331234567")));
  mvc.perform(get("/requests/"+r.getId()).with(user(account(UserRole.OPT,"OPT-3")))).andExpect(status().is3xxRedirection()).andExpect(content().string(not(containsString("assistito-private@example.org"))));
  mvc.perform(get("/requests").with(user(account(UserRole.BANCO,"BANCO")))).andExpect(status().isOk()).andExpect(content().string(not(containsString("assistito-private@example.org")))).andExpect(content().string(not(containsString("3331234567"))));
  assertTrue(notices.findAll().stream().noneMatch(n->n.getMessage().contains("assistito-private@example.org") || n.getMessage().contains("3331234567")));
 }
 @Test void legacyRequestsWithoutContactsRemainReadable() throws Exception {
  var r=requests.saveAndFlush(new ServiceRequest("OLD-CONTACT-"+UUID.randomUUID(),"OPT-1","MIS-03","Richiesta precedente"));
  mvc.perform(get("/requests/"+r.getId()).with(user(account(UserRole.BANCO,"BANCO")))).andExpect(status().isOk()).andExpect(content().string(not(containsString("id=\"ticket-contact-title\""))));
 }
 @Test void serviceAndDomainValidateBeforePersistence() {
  long count=requests.count();assertThrows(IllegalArgumentException.class,()->workflow.createRequest("OPT-1","MIS-03","Prova","SINGOLO",1,null,com.example.demo.appointments.domain.AppointmentAvailability.empty(),null,null));assertEquals(count,requests.count());
  assertThrows(IllegalArgumentException.class,()->new AssistedContact("letters",null));assertThrows(IllegalArgumentException.class,()->new AssistedContact(null,"invalid"));
 }
}
