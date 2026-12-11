package com.example.demo;

import com.example.demo.common.security.PicusUserDetails;
import com.example.demo.identity.api.UserRole;
import com.example.demo.requests.domain.*;
import com.example.demo.appointments.domain.*;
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
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest @AutoConfigureMockMvc @Transactional
class ClosedAppointmentsListTest {
    @Autowired MockMvc mvc;
    @Autowired SpringDataServiceRequestRepository requests;
    private PicusUserDetails actor(UserRole role) {return new PicusUserDetails("closed-list-test","",role,role==UserRole.BANCO ? "BANCO" : "OPT-1");}
    private ServiceRequest booked(int days) {
        var request=new ServiceRequest("CLOSED-LIST-"+UUID.randomUUID(),"OPT-1","MIS-03","Prova elenco appuntamenti");
        request.startReview();request.assignProvider("OPT-2");request.acceptAssignment();
        request.confirmAppointment(new Appointment("OPT-2",AppointmentMode.IN_SEDE,Appointment.now().plusDays(days),null,null,"Via Roma 1, Napoli",null));
        return requests.saveAndFlush(request);
    }
    @Test void listsOnlyCurrentAppointmentsOfCompletedTicketsAndSortsByAppointmentDate() throws Exception {
        var older=booked(2);older.complete("Pratica chiusa");
        var newer=booked(5);newer.confirmAppointment(new Appointment("OPT-2",AppointmentMode.ONLINE,Appointment.now().plusDays(6),"Meet","https://meet.google.com/prova",null,null));newer.complete("Chiusura definitiva");
        var stillOpen=booked(7);var cancelled=booked(8);cancelled.cancel("Rinuncia");
        var result=mvc.perform(get("/requests?section=appointments").with(user(actor(UserRole.BANCO))))
                .andExpect(status().isOk()).andExpect(view().name("requests/appointments"))
                .andExpect(model().attribute("activeSection","appointments"))
                .andExpect(content().string(containsString("data-search-for=\"appointmentsTable\"")))
                .andExpect(content().string(containsString("data-status-for=\"appointmentsTable\"")))
                .andExpect(content().string(containsString("data-pagination-label=\"Pagine degli appuntamenti\"")))
                .andExpect(content().string(containsString("Pratica chiusa")))
                .andReturn();
        @SuppressWarnings("unchecked") var list=(List<ServiceRequest>)result.getModelAndView().getModel().get("closedAppointments");
        assertTrue(list.contains(older));assertTrue(list.contains(newer));assertFalse(list.contains(stillOpen));assertFalse(list.contains(cancelled));
        assertTrue(list.indexOf(newer)<list.indexOf(older));assertEquals(1,list.stream().filter(r->r.getId().equals(newer.getId())).count());
        var html=result.getResponse().getContentAsString();
        assertTrue(html.contains("/requests/"+older.getId()));assertTrue(html.contains("/requests/"+newer.getId()));
        assertFalse(html.contains(stillOpen.getDisplayCode()));assertFalse(html.contains(cancelled.getDisplayCode()));
        assertTrue(html.contains("data-status=\"ONLINE\""));assertTrue(html.contains("data-status=\"IN_SEDE\""));
        assertTrue(html.contains("Caritas Territoriale"));assertTrue(html.contains("Croce Solidale"));
        var directory=System.getProperty("picus.preview.dir");if(directory!=null){Files.createDirectories(Path.of(directory));Files.writeString(Path.of(directory,"banco-appointments.html"),html);}
    }
    @Test void appointmentsFollowRequestsAndMapIsLastBancoTab() throws Exception {
        var html=mvc.perform(get("/requests?section=appointments").with(user(actor(UserRole.BANCO)))).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        var nav=html.substring(html.indexOf("<nav class=\"picus-topnav\""),html.indexOf("</nav>"));
        int requests=nav.indexOf("section=requests"),appointments=nav.indexOf("section=appointments"),catalog=nav.indexOf("section=catalog"),map=nav.indexOf("section=map");
        assertTrue(requests>=0 && appointments>requests && catalog>appointments && map>catalog);assertEquals(-1,nav.indexOf("<a ",map));
        assertTrue(nav.contains("aria-current=\"page\""));assertTrue(nav.contains("nav-section-icon"));
    }
    @Test void closedAppointmentsAreOnlyVisibleToBanco() throws Exception {
        for(var role:List.of(UserRole.OPT,UserRole.OPERATORE)) {
            mvc.perform(get("/requests?section=appointments").with(user(actor(role)))).andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("errorMessage"));
            mvc.perform(get("/requests?section=home").with(user(actor(role)))).andExpect(status().isOk()).andExpect(content().string(not(containsString("href=\"/requests?section=appointments\""))));
        }
        mvc.perform(get("/requests?section=appointments")).andExpect(redirectedUrl("/accedi"));
    }
}
