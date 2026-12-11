package com.example.demo;

import com.example.demo.common.security.PicusUserDetails;
import com.example.demo.identity.api.UserRole;
import com.example.demo.organizations.api.OrganizationDto;
import com.example.demo.organizations.domain.Organization;
import com.example.demo.organizations.domain.OfficeLocation;
import com.example.demo.organizations.infrastructure.OrganizationRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
import java.nio.file.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.hamcrest.Matchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest @AutoConfigureMockMvc @Transactional
class BancoMapTest {
    @Autowired MockMvc mvc;
    @Autowired OrganizationRepository organizations;
    private PicusUserDetails actor(UserRole role) { return new PicusUserDetails("map-test","",role,role==UserRole.BANCO ? "BANCO" : "OPT-1"); }
    @Test void bancoHasDedicatedMapWithSearchRadiusAndNoVisibleOrganizationList() throws Exception {
        var result=mvc.perform(get("/requests?section=map").with(user(actor(UserRole.BANCO))))
                .andExpect(status().isOk()).andExpect(view().name("requests/map"))
                .andExpect(model().attribute("activeSection","map"))
                .andExpect(content().string(containsString("id=\"banco-network-map\"")))
                .andExpect(content().string(containsString("data-mode=\"public\"")))
                .andExpect(content().string(containsString("/js/public-home.js")))
                .andExpect(content().string(containsString("id=\"public-search\"")))
                .andExpect(content().string(containsString("data-radius=\"25\"")))
                .andExpect(content().string(not(containsString("id=\"requestTable\""))))
                .andReturn();
        var html=result.getResponse().getContentAsString();
        assertTrue(html.matches("(?s).*<a(?=[^>]*href=\"/requests[?]section=map\")(?=[^>]*aria-current=\"page\")[^>]*>.*Mappa</a>.*"));
        assertTrue(html.matches("(?s).*<div(?=[^>]*id=\"public-office-list\")(?=[^>]*hidden)[^>]*>.*"));
        assertTrue(html.contains("data-profile-url=\"/requests?section=organizations&amp;organization="));
        var directory=System.getProperty("picus.preview.dir");if(directory!=null){Files.createDirectories(Path.of(directory));Files.writeString(Path.of(directory,"banco-map.html"),html);}
    }
    @Test void mapUsesSameLocatedOptOfficesAsPublicHomepageAndExcludesOperatorsAndMissingCoordinates() throws Exception {
        var opt=new Organization("MAP-OPT","OPT sulla mappa","OPT");opt.updateOffice(new OfficeLocation("Via Roma 1","Napoli","80100",40.8518,14.2681,false));organizations.save(opt);
        var operator=new Organization("MAP-OPERATOR","Operatore da escludere","OPERATORE");operator.updateOffice(new OfficeLocation("Via Roma 2","Napoli","80100",40.8518,14.2681,false));organizations.save(operator);
        organizations.save(new Organization("MAP-NO-OFFICE","OPT senza coordinate","OPT"));
        var model=mvc.perform(get("/requests?section=map").with(user(actor(UserRole.BANCO)))).andExpect(status().isOk()).andReturn().getModelAndView().getModel();
        @SuppressWarnings("unchecked") var offices=(List<OrganizationDto>)model.get("publicOffices");
        assertTrue(offices.stream().anyMatch(o->o.id().equals("MAP-OPT")));
        assertFalse(offices.stream().anyMatch(o->o.id().equals("MAP-OPERATOR")||o.id().equals("MAP-NO-OFFICE")));
        var publicModel=mvc.perform(get("/")).andExpect(status().isOk()).andReturn().getModelAndView().getModel();
        assertEquals(publicModel.get("publicOffices"),offices);
    }
    @Test void mapIsBancoOnlyAndOtherRolesCannotEnterThroughDirectUrl() throws Exception {
        for(var role:List.of(UserRole.OPT,UserRole.OPERATORE)) {
            mvc.perform(get("/requests?section=home").with(user(actor(role)))).andExpect(status().isOk())
                    .andExpect(content().string(not(containsString("href=\"/requests?section=map\""))));
            mvc.perform(get("/requests?section=map").with(user(actor(role)))).andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("errorMessage"));
        }
        mvc.perform(get("/requests?section=map")).andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/accedi"));
    }
}
