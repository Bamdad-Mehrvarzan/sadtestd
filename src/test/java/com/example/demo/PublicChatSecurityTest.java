package com.example.demo;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.hamcrest.Matchers.*;

@SpringBootTest(properties="picus.chat.api-key=") @AutoConfigureMockMvc
class PublicChatSecurityTest {
    @Autowired MockMvc mvc;
    @Test void anonymousChatIsAccessibleWithCsrfAndNoKeyHasHelpfulFallback() throws Exception {
        mvc.perform(post("/api/public/chat").with(csrf()).contentType("application/json").content("{\"message\":\"Come funziona PICUS?\"}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.available").value(false));
        mvc.perform(post("/api/public/chat").contentType("application/json").content("{\"message\":\"Ciao\"}"))
            .andExpect(status().is3xxRedirection());
    }
    @Test void homepageContainsWidgetAndServerSecretsCannotBeDownloaded() throws Exception {
        mvc.perform(get("/login")).andExpect(status().isOk()).andExpect(content().string(containsString("id=\"picus-chat\"")))
            .andExpect(content().string(containsString("data-csrf=")));
        mvc.perform(get("/config/chat-local.properties")).andExpect(status().is3xxRedirection());
    }
}
