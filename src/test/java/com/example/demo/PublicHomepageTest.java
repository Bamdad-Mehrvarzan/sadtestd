package com.example.demo;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest @AutoConfigureMockMvc
class PublicHomepageTest {
    @Autowired MockMvc mvc;
    @Test void anonymousVisitorsCanReadOptDirectoryButNotTickets() throws Exception {
        // La homepage / e /login servono entrambe la mappa pubblica
        mvc.perform(get("/")).andExpect(status().isOk())
            .andExpect(content().string(containsString("id=\"public-map\"")))
            .andExpect(content().string(containsString("Versione dimostrativa")));
        // /login gestisce le publicOffices tramite LoginController
        var result=mvc.perform(get("/login")).andExpect(status().isOk())
            .andExpect(content().string(containsString("id=\"public-map\"")))
            .andExpect(content().string(containsString("Versione dimostrativa")))
            .andReturn();
        @SuppressWarnings("unchecked") var offices=(java.util.List<com.example.demo.organizations.api.OrganizationDto>)result.getModelAndView().getModel().get("publicOffices");
        assertFalse(offices.isEmpty());
        assertTrue(offices.stream().allMatch(o->"OPT".equals(o.type()) && o.office().isLocated()));
        assertFalse(result.getModelAndView().getModel().containsKey("requests"));
        mvc.perform(get("/js/public-home.js")).andExpect(status().isOk());
        mvc.perform(get("/js/campania-map.js")).andExpect(status().isOk());
        mvc.perform(get("/geo/campania.csv")).andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.not(containsString("<html"))));
        mvc.perform(get("/geo/italy-context.json")).andExpect(status().isOk()).andExpect(content().string(containsString("provinces")));
        mvc.perform(get("/requests")).andExpect(status().is3xxRedirection());
    }
}
