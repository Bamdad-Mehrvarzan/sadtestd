package com.example.demo.chat;

import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.http.MediaType;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class GroqChatServiceTest {
    @Test void sendsApprovedContextAndServerHistoryAndParsesGroqReply() throws Exception {
        var builder=RestClient.builder().baseUrl("https://api.groq.com/openai/v1");
        var server=MockRestServiceServer.bindTo(builder).build();
        var service=new GroqChatService("test-key","test-model");
        ReflectionTestUtils.setField(service,"client",builder.build());
        server.expect(requestTo("https://api.groq.com/openai/v1/chat/completions"))
            .andExpect(header("Authorization","Bearer test-key"))
            .andExpect(jsonPath("$.model").value("test-model"))
            .andExpect(jsonPath("$.messages[0].role").value("system"))
            .andExpect(jsonPath("$.messages[1].content").value("Come funziona?"))
            .andRespond(withSuccess("{\"choices\":[{\"message\":{\"content\":\"PICUS coordina la rete.\"}}]}",MediaType.APPLICATION_JSON));
        assertEquals("PICUS coordina la rete.",service.answer(List.of(),"Come funziona?"));
        server.verify();
    }
}
