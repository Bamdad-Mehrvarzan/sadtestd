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
import com.example.demo.requests.domain.ServiceRequest;
import com.example.demo.requests.infrastructure.SpringDataServiceRequestRepository;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.access.AccessDeniedException;
import java.util.*;
import java.nio.file.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.hamcrest.Matchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest @AutoConfigureMockMvc @Transactional
class NotificationReadReceiptsTest {
    @Autowired RequestService workflow;
    @Autowired AppointmentService appointments;
    @Autowired NotificationService notifications;
    @Autowired NotificationRepository messages;
    @Autowired NotificationReadRepository receipts;
    @Autowired SpringDataServiceRequestRepository requests;
    @Autowired MockMvc mvc;
    private PicusUserDetails account(String username,UserRole role,String org){return new PicusUserDetails(username,"",role,org);}
    private PicusUserDetails banco(){return account("bank-receipts",UserRole.BANCO,"BANCO");}
    private PicusUserDetails requester(){return account("aa-requester",UserRole.OPT,"OPT-1");}
    private PicusUserDetails provider(){return account("provider-receipts",UserRole.OPT,"OPT-2");}
    private void as(PicusUserDetails account){SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(account,null,account.getAuthorities()));}
    @AfterEach void clear(){SecurityContextHolder.clearContext();}
    private ServiceRequest booked(){
        as(requester());var request=workflow.createRequest("OPT-1","MIS-03","Prova conferme di lettura");
        as(banco());workflow.startReview(request.getId());workflow.assignProvider(request.getId(),"OPT-2");
        as(provider());workflow.acceptAssignment(request.getId());as(banco());confirm(request);return request;
    }
    private void confirm(ServiceRequest request){appointments.confirm(request.getId(),new Appointment(request.getAssignedProviderOptId(),AppointmentMode.IN_SEDE,Appointment.now().plusDays(3),null,null,"Via Roma 1, Napoli",null));}
    private AppNotification appointmentNotice(String org){return messages.findAll().stream().filter(n->n.getKind()==Kind.APPOINTMENT_CONFIRMED && n.getRecipientKey().equals(NotificationService.organization(org))).findFirst().orElseThrow();}
    private NotificationService.ReadStatus receiptStatus(Long id){as(banco());return notifications.sentReadStatuses(List.of(id)).getFirst();}
    @Test void sentPageShowsPendingThenGreenReadReceiptForEachOptSeparately() throws Exception {
        var request=booked();var requesterNotice=appointmentNotice("OPT-1");var providerNotice=appointmentNotice("OPT-2");
        assertFalse(receiptStatus(requesterNotice.getId()).read());assertFalse(receiptStatus(providerNotice.getId()).read());
        as(requester());notifications.markRead(requesterNotice.getId());
        var read=receiptStatus(requesterNotice.getId());assertTrue(read.read());assertEquals(requester().getUsername(),read.readBy());assertNotNull(read.readAt());assertNotNull(read.readAtLabel());assertEquals(1,read.readerCount());assertFalse(receiptStatus(providerNotice.getId()).read());
        var result=mvc.perform(get("/notifications").param("view","sent").param("ticket",request.getId().toString()).with(user(banco())))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Inviate a OPT e operatori")))
                .andExpect(content().string(containsString("OPT richiedente"))).andExpect(content().string(containsString("OPT erogatrice")))
                .andExpect(content().string(containsString("Confermata da aa-requester")))
                .andExpect(content().string(containsString("In attesa di lettura")))
                .andExpect(content().string(containsString("notification-delivery is-read")))
                .andReturn();
        var directory=System.getProperty("picus.preview.dir");if(directory!=null){Files.createDirectories(Path.of(directory));Files.writeString(Path.of(directory,"notification-sent-receipts.html"),result.getResponse().getContentAsString());}
    }
    @Test void bancoViewingSentMessagesDoesNotGenerateReadReceipts() throws Exception {
        var request=booked();long before=receipts.count();as(banco());assertEquals(4,notifications.sent(0,request.getId()).getTotalElements());
        mvc.perform(get("/notifications?view=sent").with(user(banco()))).andExpect(status().isOk()).andExpect(content().string(not(containsString("/notifications/read-all"))));
        assertEquals(before,receipts.count());assertFalse(receiptStatus(appointmentNotice("OPT-1").getId()).read());
    }
    @Test void colleaguesKeepPersonalUnreadStateAndFirstReceiptIsPreserved(){
        booked();var notice=appointmentNotice("OPT-1");var colleague=account("zz-colleague",UserRole.OPERATORE,"OPT-1");
        as(requester());notifications.markRead(notice.getId());var first=receiptStatus(notice.getId());
        as(colleague);assertEquals(2,notifications.unreadCount());notifications.markRead(notice.getId());
        as(requester());notifications.markRead(notice.getId());var latest=receiptStatus(notice.getId());
        assertEquals(2,latest.readerCount());assertEquals(first.readBy(),latest.readBy());assertEquals(first.readAt(),latest.readAt());
    }
    @Test void openingOrMarkingAllCreatesRealReceiptsButThirdPartiesCannot() throws Exception {
        booked();var requesterNotice=appointmentNotice("OPT-1");var providerNotice=appointmentNotice("OPT-2");
        mvc.perform(post("/notifications/"+requesterNotice.getId()+"/read").with(user(account("third",UserRole.OPT,"OPT-9"))).with(csrf())).andExpect(flash().attributeExists("errorMessage"));
        assertFalse(receiptStatus(requesterNotice.getId()).read());
        mvc.perform(post("/notifications/"+requesterNotice.getId()+"/open").with(user(requester())).with(csrf())).andExpect(status().is3xxRedirection());assertTrue(receiptStatus(requesterNotice.getId()).read());assertFalse(receiptStatus(providerNotice.getId()).read());
        mvc.perform(post("/notifications/read-all").with(user(provider())).with(csrf())).andExpect(status().is3xxRedirection());assertTrue(receiptStatus(providerNotice.getId()).read());
    }
    @Test void receiptPageAndJsonAreBancoOnlyAndExcludeBancoInboxNotifications() throws Exception {
        booked();var notice=appointmentNotice("OPT-1");var incoming=messages.findAll().stream().filter(n->n.getRecipientKey().equals(NotificationService.BANCO)).findFirst().orElseThrow();
        for(var account:List.of(requester(),provider(),account("operator",UserRole.OPERATORE,"OPT-2"))){
            mvc.perform(get("/notifications?view=sent").with(user(account))).andExpect(redirectedUrl("/notifications")).andExpect(flash().attributeExists("errorMessage"));
            mvc.perform(get("/notifications/sent/read-status").param("ids",notice.getId().toString()).with(user(account))).andExpect(redirectedUrl("/notifications"));
        }
        mvc.perform(get("/notifications/sent/read-status").param("ids",notice.getId()+","+incoming.getId()).with(user(banco())))
                .andExpect(status().isOk()).andExpect(jsonPath("$.statuses.length()").value(1)).andExpect(jsonPath("$.statuses[0].id").value(notice.getId().intValue())).andExpect(jsonPath("$.statuses[0].read").value(false));
        mvc.perform(get("/notifications/sent/read-status").param("ids",notice.getId().toString()).with(anonymous())).andExpect(redirectedUrl("/accedi"));
        as(provider());assertThrows(AccessDeniedException.class,()->notifications.sent(0,null));
    }
    @Test void ticketFilterAndPaginationOnlyShowSelectedPractice() throws Exception {
        var first=booked();for(int i=0;i<7;i++){as(banco());confirm(first);}var second=booked();
        as(banco());var page=notifications.sent(0,first.getId());assertTrue(page.getTotalPages()>1);assertTrue(page.getContent().stream().allMatch(n->n.requestId().equals(first.getId())));
        mvc.perform(get("/notifications").param("view","sent").param("ticket",first.getId().toString()).param("page","1").with(user(banco())))
                .andExpect(status().isOk()).andExpect(model().attribute("notificationTicket",first.getId()))
                .andExpect(content().string(not(containsString(second.getDisplayCode()))));
        var history=mvc.perform(get("/requests/"+first.getId()).param("panel","history").with(user(banco()))).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();assertTrue(history.contains("Conferme di lettura"));assertTrue(history.contains("view=sent&amp;ticket="+first.getId()));
    }
    @Test void confirmedReceiptRemainsAfterTicketDeletionWithoutBrokenTicketLink(){
        var request=booked();var notice=appointmentNotice("OPT-1");as(requester());notifications.markRead(notice.getId());as(banco());workflow.deleteRequest(request.getId());
        var row=notifications.sent(0,request.getId()).getContent().stream().filter(n->n.id().equals(notice.getId())).findFirst().orElseThrow();assertTrue(row.receipt().read());assertFalse(row.ticketAvailable());assertEquals(requester().getUsername(),row.receipt().readBy());
    }
    @Test void independentOperatorReceivesAndAcknowledgesItsOwnNotification() throws Exception {
        var request=new ServiceRequest("OP-RECEIPT-"+UUID.randomUUID(),"OPT-1","MIS-03","");
        request.startReview();request.assignProvider("OP-INDEPENDENT");request.acceptAssignment();requests.saveAndFlush(request);
        as(banco());confirm(request);
        var notice=appointmentNotice("OP-INDEPENDENT");
        var independent=account("independent-reader",UserRole.OPERATORE,"OP-INDEPENDENT");
        as(independent);assertEquals(1,notifications.unreadCount());notifications.markRead(notice.getId());assertEquals(0,notifications.unreadCount());
        assertTrue(receiptStatus(notice.getId()).read());assertEquals("independent-reader",receiptStatus(notice.getId()).readBy());
        assertFalse(receiptStatus(appointmentNotice("OPT-1").getId()).read());
        mvc.perform(get("/notifications").with(user(independent))).andExpect(status().isOk());
    }

}
