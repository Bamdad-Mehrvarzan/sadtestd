package com.example.demo.chat;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import java.util.*;

class PublicChatControllerTest {
    @Test void groqErrorsAreDistinguishedWithoutExposingResponseBodies() {
        for(int code : new int[]{400,401,403,404,429,500}) {
            var service=mock(GroqChatService.class);when(service.configured()).thenReturn(true);
            when(service.answer(anyList(),anyString())).thenThrow(
                org.springframework.web.client.HttpClientErrorException.create(
                    org.springframework.http.HttpStatusCode.valueOf(code),"Failure",
                    org.springframework.http.HttpHeaders.EMPTY,"private-key-and-content".getBytes(),null));
            var response=new PublicChatController(service).ask(new PublicChatController.Question("Ciao"),new MockHttpSession());
            assertEquals(code==429 ? 429 : 503,response.getStatusCode().value());
            assertFalse(response.getBody().reply().contains("private-key-and-content"));
            if(code==404)assertTrue(response.getBody().reply().contains("modello"));
            if(code==429)assertTrue(response.getBody().reply().contains("limite"));
        }
    }
    @Test void missingKeyDoesNotCallProvider() {
        var service=mock(GroqChatService.class);
        var reply=new PublicChatController(service).ask(new PublicChatController.Question("Aiuto"),new MockHttpSession());
        assertEquals(200,reply.getStatusCode().value());assertFalse(reply.getBody().available());
        verify(service,never()).answer(anyList(),anyString());
    }
    @Test void providerFailuresNeverExposeSecretsOrTechnicalErrors() {
        var service=mock(GroqChatService.class);when(service.configured()).thenReturn(true);
        when(service.answer(anyList(),anyString())).thenThrow(new IllegalStateException("Authorization Bearer secret-key"));
        var reply=new PublicChatController(service).ask(new PublicChatController.Question("Aiuto"),new MockHttpSession());
        assertEquals(503,reply.getStatusCode().value());assertFalse(reply.getBody().reply().contains("secret-key"));
    }
    @Test void sessionsAreIsolatedAndImmediateRepeatedRequestsAreLimited() {
        var service=mock(GroqChatService.class);when(service.configured()).thenReturn(true);
        when(service.answer(anyList(),anyString())).thenReturn("Risposta");
        var controller=new PublicChatController(service);var first=new MockHttpSession();
        assertEquals(200,controller.ask(new PublicChatController.Question("Prima"),first).getStatusCode().value());
        assertEquals(429,controller.ask(new PublicChatController.Question("Ripeti"),first).getStatusCode().value());
        assertEquals(200,controller.ask(new PublicChatController.Question("Altra sessione"),new MockHttpSession()).getStatusCode().value());
        verify(service).answer(List.of(),"Altra sessione");
    }
    @Test void invalidMessagesAreRejectedBeforeCallingProvider() throws Exception {
        var service=mock(GroqChatService.class);
        var mvc=MockMvcBuilders.standaloneSetup(new PublicChatController(service)).build();
        for(var text:List.of("", "x".repeat(801))) {
            mvc.perform(post("/api/public/chat").contentType("application/json").content("{\"message\":\""+text+"\"}"))
                .andExpect(status().isBadRequest());
        }
        verifyNoInteractions(service);
    }
}
