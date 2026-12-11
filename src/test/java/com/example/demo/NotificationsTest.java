package com.example.demo;

import com.example.demo.appointments.application.AppointmentService;
import com.example.demo.appointments.domain.*;
import com.example.demo.common.events.RequestWorkflowEvent.Kind;
import com.example.demo.common.security.PicusUserDetails;
import com.example.demo.identity.api.UserRole;
import com.example.demo.notifications.application.NotificationService;
import com.example.demo.notifications.domain.AppNotification;
import com.example.demo.notifications.infrastructure.*;
import com.example.demo.requests.application.RequestService;
import com.example.demo.requests.domain.*;
import com.example.demo.requests.infrastructure.SpringDataServiceRequestRepository;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.*;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;
import java.nio.file.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.hamcrest.Matchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:notifications_test;DB_CLOSE_ON_EXIT=FALSE")
@AutoConfigureMockMvc
@Transactional
class NotificationsTest {
    @Autowired MockMvc mvc;
    @Autowired RequestService workflow;
    @Autowired AppointmentService appointments;
    @Autowired NotificationService notifications;
    @Autowired NotificationRepository messages;
    @Autowired NotificationReadRepository receipts;
    @Autowired SpringDataServiceRequestRepository requests;
    @Autowired PlatformTransactionManager transactions;
    private PicusUserDetails account(String username,UserRole role,String org){return new PicusUserDetails(username,"",role,org);}
    private PicusUserDetails banco(){return account("banco-notifications",UserRole.BANCO,"BANCO");}
    private PicusUserDetails requester(){return account("requester-notifications",UserRole.OPT,"OPT-1");}
    private PicusUserDetails provider(){return account("provider-notifications",UserRole.OPT,"OPT-2");}
    private void as(PicusUserDetails user){SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(user,null,user.getAuthorities()));}
    @AfterEach void clear(){SecurityContextHolder.clearContext();}
    private ServiceRequest create(){as(requester());return workflow.createRequest("OPT-1","MIS-03","Prova notifiche","SINGOLO",1,"Aversa (CE)");}
    private ServiceRequest accepted(){var request=create();as(banco());workflow.startReview(request.getId());workflow.assignProvider(request.getId(),"OPT-2");as(provider());workflow.acceptAssignment(request.getId());return request;}
    private Appointment appointment(String provider){return new Appointment(provider,AppointmentMode.IN_SEDE,Appointment.now().plusDays(3),null,null,"Via Roma 1, Napoli",null);}
    private void confirm(ServiceRequest request){as(banco());appointments.confirm(request.getId(),appointment(request.getAssignedProviderOptId()));}
    private List<AppNotification> kind(Kind kind){return messages.findAll().stream().filter(n->n.getKind()==kind).toList();}
    private AppNotification message(Kind kind,String org){return kind(kind).stream().filter(n->n.getRecipientKey().equals(NotificationService.organization(org))).findFirst().orElseThrow();}
    private long unread(PicusUserDetails user){as(user);return notifications.unreadCount();}

    @Test void newRequestsAndProviderResponsesReachBancoWithoutLeakingInternalStepsToRequester(){
        var request=create();assertEquals(1,unread(banco()));assertEquals(0,unread(requester()));assertEquals(0,unread(provider()));
        as(banco());workflow.startReview(request.getId());workflow.assignProvider(request.getId(),"OPT-2");
        assertEquals(1,unread(requester()));assertEquals(1,unread(provider()));
        as(provider());workflow.acceptAssignment(request.getId());assertEquals(2,unread(banco()));
        assertEquals(1,unread(requester()));assertEquals(1,kind(Kind.ACCEPTED).size());assertEquals(NotificationService.BANCO,kind(Kind.ACCEPTED).getFirst().getRecipientKey());
        assertTrue(messages.findAll().stream().filter(n->n.getRecipientKey().equals(NotificationService.organization("OPT-1"))).allMatch(n->n.getKind()==Kind.REQUEST_STARTED));
    }
    @Test void confirmedUpdatedAndClosedAppointmentsNotifyBothParticipatingOrganizations(){
        var request=accepted();long requesterBefore=unread(requester()),providerBefore=unread(provider());confirm(request);
        assertEquals(2,kind(Kind.APPOINTMENT_CONFIRMED).size());assertEquals(requesterBefore+1,unread(requester()));assertEquals(providerBefore+1,unread(provider()));
        assertTrue(message(Kind.APPOINTMENT_CONFIRMED,"OPT-1").getMessage().contains("In sede"));
        confirm(request);assertEquals(2,kind(Kind.APPOINTMENT_UPDATED).size());
        as(banco());workflow.complete(request.getId(),"Pratica conclusa");assertEquals(2,kind(Kind.COMPLETED).size());
        assertEquals(0,unread(account("third",UserRole.OPT,"OPT-9")));
    }
    @Test void organizationsActingAsBothRequesterAndProviderGetOneNotificationPerAppointment(){
        var request=new ServiceRequest("SAME-ORG-"+UUID.randomUUID(),"OPT-2","MIS-03","");request.startReview();request.assignProvider("OPT-2");request.acceptAssignment();requests.saveAndFlush(request);
        confirm(request);assertEquals(1,kind(Kind.APPOINTMENT_CONFIRMED).size());
    }
    @Test void rejectedAssignmentsRevocationsAndCancellationsFollowTheirRecipients(){
        var request=create();as(banco());workflow.startReview(request.getId());workflow.assignProvider(request.getId(),"OPT-2");
        as(provider());workflow.declineAssignment(request.getId(),"Disponibilità esaurita");assertEquals(1,kind(Kind.DECLINED).size());assertEquals(NotificationService.BANCO,kind(Kind.DECLINED).getFirst().getRecipientKey());
        as(banco());workflow.assignProvider(request.getId(),"OPT-04");workflow.revokeAssignment(request.getId(),"Incarico non più necessario");assertEquals(NotificationService.organization("OPT-04"),kind(Kind.REVOKED).getFirst().getRecipientKey());
        workflow.reject(request.getId(),"Chiusura senza erogazione");assertEquals(NotificationService.organization("OPT-1"),kind(Kind.REJECTED).getFirst().getRecipientKey());
        var cancelled=create();as(requester());workflow.cancel(cancelled.getId(),"Rinuncia");assertEquals(NotificationService.BANCO,kind(Kind.CANCELLED).getFirst().getRecipientKey());
    }
    @Test void failedOperationsAndTransactionRollbackDoNotProduceNotifications(){
        var request=accepted();long before=messages.count();as(requester());assertThrows(org.springframework.security.access.AccessDeniedException.class,()->workflow.acceptAssignment(request.getId()));assertEquals(before,messages.count());
        as(banco());assertThrows(InvalidStateTransitionException.class,()->workflow.startReview(request.getId()));assertEquals(before,messages.count());
        var transaction=new TransactionTemplate(transactions);transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        assertThrows(IllegalStateException.class,()->transaction.execute(status->{as(requester());workflow.createRequest("OPT-1","MIS-03","Rollback notifiche");throw new IllegalStateException("rollback");}));
        assertEquals(before,messages.count());
    }
    @Test void readStateIsPersistentPerAccountAndDoesNotMarkColleaguesOrOtherOrganizations(){
        var request=accepted();confirm(request);var notice=message(Kind.APPOINTMENT_CONFIRMED,"OPT-1");
        var colleague=account("colleague",UserRole.OPERATORE,"OPT-1");long before=unread(requester());assertEquals(before,unread(colleague));
        as(requester());notifications.markRead(notice.getId());assertEquals(before-1,notifications.unreadCount());
        assertEquals(before,unread(colleague));assertEquals(2,unread(provider()));
        as(requester());notifications.markRead(notice.getId());assertEquals(before-1,notifications.unreadCount());
        notifications.markAllRead();assertEquals(0,notifications.unreadCount());assertEquals(before,unread(colleague));assertEquals(2,unread(provider()));
    }
    @Test void notificationPagesAndBadgeShowOnlyOwnedUnreadMessagesAndReadsRequireCsrf() throws Exception {
        create();
        var html=mvc.perform(get("/requests?section=home").with(user(banco()))).andExpect(status().isOk()).andExpect(content().string(containsString("picus-notification-bell has-unread"))).andReturn().getResponse().getContentAsString();
        assertTrue(html.contains("data-unread-count=\"1\""));assertTrue(html.contains("notification-badge"));
        var result=mvc.perform(get("/notifications").with(user(banco()))).andExpect(status().isOk()).andExpect(view().name("notifications/index")).andExpect(content().string(containsString("Nuova richiesta ricevuta"))).andReturn();
        var directory=System.getProperty("picus.preview.dir");if(directory!=null){Files.createDirectories(Path.of(directory));Files.writeString(Path.of(directory,"notifications-banco.html"),result.getResponse().getContentAsString());}
        mvc.perform(get("/notifications/unread-count").with(user(banco()))).andExpect(status().isOk()).andExpect(jsonPath("$.unreadCount").value(1));
        var notice=kind(Kind.REQUEST_CREATED).getFirst();
        mvc.perform(post("/notifications/"+notice.getId()+"/read").with(user(banco()))).andExpect(redirectedUrl("/accedi?session_expired"));assertEquals(0,receipts.count());
        mvc.perform(post("/notifications/"+notice.getId()+"/read").with(user(provider())).with(csrf())).andExpect(flash().attributeExists("errorMessage"));assertEquals(0,receipts.count());
        mvc.perform(get("/notifications").with(user(provider()))).andExpect(content().string(not(containsString("Nuova richiesta ricevuta"))));
        mvc.perform(get("/notifications").with(anonymous())).andExpect(redirectedUrl("/accedi"));mvc.perform(get("/notifications/unread-count").with(anonymous())).andExpect(redirectedUrl("/accedi"));
    }
    @Test void openingMarksOnlyOwnedNotificationAndRedirectsToCorrectTicketSection() throws Exception {
        var request=accepted();confirm(request);var notice=message(Kind.APPOINTMENT_CONFIRMED,"OPT-1");
        mvc.perform(post("/notifications/"+notice.getId()+"/open").with(user(requester())).with(csrf())).andExpect(redirectedUrl("/requests/"+request.getId()+"?panel=appointment"));
        assertEquals(1,unread(requester()));
        mvc.perform(post("/notifications/"+notice.getId()+"/open").with(user(provider())).with(csrf())).andExpect(redirectedUrl("/notifications")).andExpect(flash().attributeExists("errorMessage"));
        assertEquals(2,unread(provider()));
    }
    @Test void reassignedAndDeletedTicketsDoNotExposeUnauthorizedOrBrokenLinks() throws Exception {
        var request=accepted();var original=message(Kind.ASSIGNED,"OPT-2");as(banco());workflow.assignProvider(request.getId(),"OPT-04","Cambio concordato");
        assertEquals(1,kind(Kind.ASSIGNED).stream().filter(n->n.getRecipientKey().equals(NotificationService.organization("OPT-04"))).count());
        mvc.perform(post("/notifications/"+original.getId()+"/open").with(user(provider())).with(csrf())).andExpect(redirectedUrl("/notifications")).andExpect(flash().attributeExists("errorMessage"));
        as(banco());workflow.deleteRequest(request.getId());
        var requesterNotice=message(Kind.REQUEST_STARTED,"OPT-1");mvc.perform(post("/notifications/"+requesterNotice.getId()+"/open").with(user(requester())).with(csrf())).andExpect(redirectedUrl("/notifications")).andExpect(flash().attributeExists("errorMessage"));
    }
    @Test void filteringPaginationAndReadAllKeepAccountBoundaries() throws Exception {
        var request=accepted();for(int i=0;i<14;i++)confirm(request);
        mvc.perform(get("/notifications").param("filter","unread").with(user(requester()))).andExpect(status().isOk()).andExpect(model().attribute("notificationPage",hasProperty("totalElements",is(15L))));
        mvc.perform(get("/notifications").param("page","1").with(user(requester()))).andExpect(status().isOk()).andExpect(content().string(containsString("Pagina 2 di 2")));
        mvc.perform(post("/notifications/read-all").with(user(requester())).with(csrf())).andExpect(redirectedUrl("/notifications"));assertEquals(0,unread(requester()));assertEquals(15,unread(provider()));
        mvc.perform(get("/notifications").param("filter","unread").with(user(requester()))).andExpect(status().isOk()).andExpect(content().string(containsString("Hai letto tutte le notifiche")));
    }
}
