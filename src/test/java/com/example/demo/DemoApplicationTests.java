package com.example.demo;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import com.example.demo.common.security.PicusUserDetails;
import com.example.demo.identity.api.UserRole;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class DemoApplicationTests {

    @Autowired
    private MockMvc mvc;

    @Test
    void logoutReturnsToAnAvailableLoginPage() throws Exception {
        var session = new org.springframework.mock.web.MockHttpSession();
        mvc.perform(post("/logout").session(session).with(csrf())
                .with(user(new PicusUserDetails("opt1", "", UserRole.OPT, "OPT-1"))))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/accedi?logout"));
        org.junit.jupiter.api.Assertions.assertTrue(session.isInvalid());
        mvc.perform(get("/accedi?logout")).andExpect(status().isOk());
        mvc.perform(get("/accedi")).andExpect(status().isOk());
        mvc.perform(get("/accedi?session_expired")).andExpect(status().isOk());
        mvc.perform(get("/requests")).andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/accedi"));
    }

    @Test
    void loginAcceptsValidCredentialsAndShowsInvalidCredentialsFeedback() throws Exception {
        mvc.perform(get("/accedi")).andExpect(status().isOk())
                .andExpect(view().name("accedi"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("name=\"_csrf\"")));
        mvc.perform(post("/login").with(csrf()).param("username", "opt1").param("password", "password"))
                .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/requests?section=home"))
                .andExpect(org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated());
        mvc.perform(post("/login").with(csrf()).param("username", "opt1").param("password", "wrong"))
                .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/accedi?error"));
        mvc.perform(get("/accedi?error")).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Nome utente o password non validi.")));    }

    @Test
    void longNotesProduceValidationFeedback() throws Exception {
        var banco = user(new PicusUserDetails("banco", "", UserRole.BANCO, "BANCO"));
        mvc.perform(post("/requests/2/complete").with(banco).with(csrf())
                .param("outcomeNotes", "x".repeat(1001)))
                .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/requests/2"))
                .andExpect(flash().attributeExists("errorMessage"));
        var opt = user(new PicusUserDetails("opt1", "", UserRole.OPT, "OPT-1"));
        mvc.perform(post("/requests").param("assistedPhone","3331234567").with(opt).with(csrf())
                .param("measureCode", "MIS-01").param("description", "x".repeat(1001)))
                .andExpect(status().isOk()).andExpect(view().name("requests/create"))
                .andExpect(model().attributeHasFieldErrors("form", "description"));
    }

    @Test
    void bancoPagesRender() throws Exception {
        var banco = user(new PicusUserDetails("banco", "", UserRole.BANCO, "BANCO"));
        mvc.perform(get("/requests").with(banco)).andExpect(status().isOk()).andExpect(view().name("requests/list"));
        mvc.perform(get("/requests/new").with(banco)).andExpect(status().isOk()).andExpect(view().name("requests/create"));
        mvc.perform(get("/requests/1").with(banco)).andExpect(status().isOk()).andExpect(view().name("requests/detail"));
    }

    @Test
    void optAndOperatorPagesRenderWithTheirRoles() throws Exception {
        var opt = user(new PicusUserDetails("opt1", "", UserRole.OPT, "OPT-1"));
        var operator = user(new PicusUserDetails("operatore", "", UserRole.OPERATORE, "OPT-1"));
        mvc.perform(get("/requests").with(opt)).andExpect(status().isOk());
        mvc.perform(get("/requests/1").with(opt)).andExpect(status().isOk());
        mvc.perform(get("/requests").with(operator)).andExpect(status().isOk());
        mvc.perform(get("/requests/new").with(operator)).andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/requests"));
    }

	@Test
	void contextLoads() {
	}

}
