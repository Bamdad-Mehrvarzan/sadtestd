package com.example.demo;

import com.example.demo.appointments.application.AppointmentService;
import com.example.demo.appointments.web.AppointmentController;
import com.example.demo.identity.api.*;
import com.example.demo.requests.application.RequestNotFoundException;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.mockito.Mockito.*;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class AppointmentStorageFailureTest {
    @Test void failedChangeReturnsToTicketAndRetainsInputWithoutLeakingSql() throws Exception {
        var service=mock(AppointmentService.class);
        doThrow(new DataIntegrityViolationException("SQL private app_notifications ENUM")).when(service).requestChange(71L,"Motivo originale","Lunedì");
        var mvc=MockMvcBuilders.standaloneSetup(new AppointmentController(service,mock(IdentityApi.class))).build();
        mvc.perform(post("/requests/71/appointment-changes").param("reason","Motivo originale").param("alternatives","Lunedì"))
            .andExpect(redirectedUrl("/requests/71?panel=appointment"))
            .andExpect(flash().attribute("changeReason","Motivo originale"))
            .andExpect(flash().attribute("changeAlternatives","Lunedì"))
            .andExpect(flash().attribute("errorMessage",allOf(containsString("Salvataggio non riuscito"),not(containsString("SQL")))))
            .andExpect(flash().attributeCount(5));
    }
    @Test void failedDecisionReturnsMotivationAndNoSuccessMessage() throws Exception {
        var service=mock(AppointmentService.class);
        doThrow(new DataIntegrityViolationException("SQL internal detail")).when(service).declineChange(71L,"Motivo del Banco");
        var mvc=MockMvcBuilders.standaloneSetup(new AppointmentController(service,mock(IdentityApi.class))).build();
        mvc.perform(post("/requests/71/appointment-changes/decline").param("reason","Motivo del Banco"))
            .andExpect(redirectedUrl("/requests/71?panel=appointment"))
            .andExpect(flash().attribute("changeDeclineReason","Motivo del Banco"))
            .andExpect(flash().attribute("errorMessage",not(containsString("SQL"))))
            .andExpect(flash().attributeCount(3));
    }
    @Test void deletedTicketReturnsToList() throws Exception {
        var service=mock(AppointmentService.class);
        doThrow(new RequestNotFoundException("Richiesta non trovata")).when(service).requestChange(71L,"Motivo","");
        var mvc=MockMvcBuilders.standaloneSetup(new AppointmentController(service,mock(IdentityApi.class))).build();
        mvc.perform(post("/requests/71/appointment-changes").param("reason","Motivo"))
            .andExpect(redirectedUrl("/requests")).andExpect(flash().attribute("errorMessage","Richiesta non più disponibile."));
    }
}
