package com.example.demo;

import com.example.demo.common.security.PicusUserDetails;
import com.example.demo.identity.api.UserRole;
import com.example.demo.organizations.domain.OfficeLocation;
import com.example.demo.organizations.infrastructure.OrganizationRepository;
import com.example.demo.requests.domain.*;
import com.example.demo.requests.infrastructure.SpringDataServiceRequestRepository;
import com.example.demo.geography.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import static org.junit.jupiter.api.Assertions.*;
import static org.hamcrest.Matchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import java.util.*;

@SpringBootTest @AutoConfigureMockMvc @Transactional
class GeographicSelectionTest {
    @Autowired MockMvc mvc;
    @Autowired OrganizationRepository organizations;
    @Autowired SpringDataServiceRequestRepository requests;
    @Autowired jakarta.persistence.EntityManager em;
    @Autowired com.example.demo.bootstrap.DataInitializer initializer;
    private PicusUserDetails banco() { return new PicusUserDetails("banco","",UserRole.BANCO,"BANCO"); }
    private ServiceRequest ticket() {
        var request=new ServiceRequest("GEO-"+UUID.randomUUID(),"OPT-1","MIS-01","Prova geografica");
        org.springframework.test.util.ReflectionTestUtils.setField(request,"originMunicipality","Napoli");
        request.startReview(); return requests.saveAndFlush(request);
    }
    @Test void ticketRendersMapDistancesAndRadiusWithoutChangingTicketOrHistory() throws Exception {
        var ticket=ticket(); var code=ticket.getCode();
        org.springframework.test.util.ReflectionTestUtils.setField(ticket,"originMunicipality","Aversa (CE)");
        var result=mvc.perform(get("/requests/"+ticket.getId()).with(user(banco())).param("radiusKm","50"))
            .andExpect(status().isOk()).andExpect(model().attribute("radiusKm",50.0))
            .andExpect(content().string(containsString("campania-map")))
            .andExpect(content().string(matchesPattern("(?s).*class=\"geo-requester-town\"[^>]*>\\s*<span>Comune dell'assistito</span>\\s*<strong>Aversa \\(CE\\)</strong>.*")))
            .andExpect(content().string(containsString("Comune dell'assistito: <strong>Aversa (CE)</strong>")))
            .andExpect(content().string(containsString("OPT richiedente")))
            .andExpect(content().string(containsString("Sede fittizia")))
            .andExpect(content().string(containsString("in linea d’aria")))
            .andReturn();
        @SuppressWarnings("unchecked") var providers=(List<NearbyProvider>)result.getModelAndView().getModel().get("eligibleProviders");
        assertFalse(providers.isEmpty());
        double last=-1; for(var p:providers) { assertNotNull(p.distanceKm()); assertTrue(p.distanceKm()>=last); assertTrue(p.distanceKm()<=50); last=p.distanceKm(); }
        assertEquals(code,ticket.getCode()); assertTrue(ticket.getAssignmentHistory().isEmpty());
        assertEquals(RequestStatus.IN_PROGRAMMAZIONE,ticket.getStatus());
    }
    @Test void assignmentDistancesAndRadiusUseAssistedTownEvenWithOptInSalerno() throws Exception {
        var ticket=ticket();
        org.springframework.test.util.ReflectionTestUtils.setField(ticket,"originMunicipality","Aversa (CE)");
        organizations.findById("OPT-1").orElseThrow().updateOffice(DemoOffices.forOrganization("OPT-2"));
        var result=mvc.perform(get("/requests/"+ticket.getId()).with(user(banco())).param("radiusKm","25"))
            .andExpect(status().isOk()).andExpect(model().attribute("radiusKm",25.0))
            .andExpect(content().string(containsString("data-distance-lat=\"40.9731\"")))
            .andExpect(content().string(containsString("data-distance-lon=\"14.2061\"")))
            .andExpect(content().string(containsString("data-lat=\"40.6824\"")))
            .andReturn();
        @SuppressWarnings("unchecked") var visible=(List<NearbyProvider>)result.getModelAndView().getModel().get("eligibleProviders");
        assertFalse(visible.isEmpty());
        for(var provider:visible) {
            double expected=CampaniaGeography.distanceKm(40.9731,14.2061,provider.office().getLatitude(),provider.office().getLongitude());
            assertEquals(expected,provider.distanceKm(),0.000001);assertTrue(expected<=25);
        }
        assertEquals("Aversa (CE)",ticket.getOriginMunicipality());
        assertTrue(ticket.getAssignmentHistory().isEmpty());
    }
    @Test void missingAssistedTownDoesNotBorrowOptCoordinates() throws Exception {
        var ticket=ticket();
        org.springframework.test.util.ReflectionTestUtils.setField(ticket,"originMunicipality",null);
        var result=mvc.perform(get("/requests/"+ticket.getId()).with(user(banco())).param("radiusKm","10"))
            .andExpect(status().isOk()).andExpect(model().attributeDoesNotExist("radiusKm"))
            .andExpect(content().string(containsString("Comune dell'assistito non localizzato")))
            .andReturn();
        @SuppressWarnings("unchecked") var visible=(List<NearbyProvider>)result.getModelAndView().getModel().get("eligibleProviders");
        assertFalse(visible.isEmpty());assertTrue(visible.stream().allMatch(p->p.distanceKm()==null));
    }
    @Test void officeUpdatePersistsAndRejectsPointsOutsideCampania() throws Exception {
        mvc.perform(post("/requests/organizations/OPT-1/office").with(user(banco())).with(csrf())
            .param("address","Sede fittizia test").param("city","Caserta").param("postcode","81100")
            .param("latitude","41.0744").param("longitude","14.3325").param("demo","true"))
            .andExpect(flash().attributeExists("successMessage"));
        em.flush(); em.clear();
        var saved=organizations.findById("OPT-1").orElseThrow().getOffice();
        assertEquals("Caserta",saved.getCity()); assertEquals(41.0744,saved.getLatitude()); assertTrue(saved.isDemo());
        mvc.perform(post("/requests/organizations/OPT-1/office").with(user(banco())).with(csrf())
            .param("address","Sede non ammessa").param("city","Roma").param("postcode","00100")
            .param("latitude","41.9028").param("longitude","12.4964"))
            .andExpect(flash().attributeExists("errorMessage"));
        assertEquals("Caserta",organizations.findById("OPT-1").orElseThrow().getOffice().getCity());
    }
    @Test void partnersCannotModifyAnyOfficeOrSeeProviderRanking() throws Exception {
        var ticket=ticket();
        for(var role:new UserRole[]{UserRole.OPT,UserRole.OPERATORE}) {
            var partner=new PicusUserDetails("partner","",role,"OPT-1");
            mvc.perform(post("/requests/organizations/OPT-2/office").with(user(partner)).with(csrf())
                .param("address","Sede fittizia").param("city","Caserta").param("postcode","81100")
                .param("latitude","41.0744").param("longitude","14.3325"))
                .andExpect(flash().attributeExists("errorMessage"));
            mvc.perform(get("/requests/"+ticket.getId()).with(user(partner)))
                .andExpect(status().isOk()).andExpect(model().attributeDoesNotExist("eligibleProviders"));
        }
    }
    @Test void missingRequesterAndInvalidRadiusExplainFallbackWithoutBreakingDetail() throws Exception {
        var ticket=ticket();
        mvc.perform(get("/requests/"+ticket.getId()).with(user(banco())).param("radiusKm","-20"))
            .andExpect(status().isOk()).andExpect(model().attributeExists("locationError"));
        org.springframework.test.util.ReflectionTestUtils.setField(ticket,"originMunicipality","Comune inesistente");
        requests.saveAndFlush(ticket); em.clear();
        mvc.perform(get("/requests/"+ticket.getId()).with(user(banco())).param("radiusKm","10"))
            .andExpect(status().isOk()).andExpect(model().attributeExists("locationError"))
            .andExpect(content().string(containsString("Comune dell'assistito non localizzato")))
            .andReturn();
    }
    @Test void startupFillsOnlyMissingOfficesAndPreservesNamesTicketsAndConfiguredLocations() {
        var custom=new OfficeLocation("Sede demo personalizzata","Caserta","81100",41.0744,14.3325,true);
        var org=organizations.findById("OPT-1").orElseThrow(); org.updateOffice(custom);
        organizations.save(new com.example.demo.organizations.domain.Organization("GEO-OP","Nome operatore esistente","OPERATORE"));
        var ticket=ticket(); var id=ticket.getId(); var code=ticket.getCode(); long count=requests.count();
        initializer.run(); em.flush(); em.clear();
        assertEquals("Sede demo personalizzata",organizations.findById("OPT-1").orElseThrow().getOffice().getAddress());
        var legacy=organizations.findById("GEO-OP").orElseThrow();
        assertEquals("Nome operatore esistente",legacy.getName()); assertTrue(legacy.getOffice().isLocated());
        assertEquals(count,requests.count()); assertEquals(code,requests.findById(id).orElseThrow().getCode());
    }
    private ServiceRequest radiusTicket(boolean providers) {
        String measure="MIS-RADIUS-TEST";
        em.persist(new com.example.demo.catalog.domain.CatalogMeasure(measure,"Misura raggio","",true));
        if (providers) {
            for (var spec : List.of(new String[]{"RADIUS-OP","OPERATORE","OPT-7"},
                    new String[]{"RADIUS-OPT","OPT","OPT-2"}, new String[]{"RADIUS-FAR","OPT","OPT-9"})) {
                var org=new com.example.demo.organizations.domain.Organization(spec[0],spec[0],spec[1]);
                org.updateOffice(DemoOffices.forOrganization(spec[2]));
                if (spec[0].equals("RADIUS-OP")) {
                    var town=CampaniaMunicipalities.resolve("Napoli").orElseThrow();
                    org.updateOffice(new OfficeLocation("Sede fittizia di test","Napoli","80100",
                            town.latitude()+0.18,town.longitude(),true));
                }
                organizations.save(org);
                em.persist(new com.example.demo.providers.domain.ProviderEntity("PROV-"+spec[0],spec[0],spec[0],List.of(measure)));
            }
        }
        var ticket=new ServiceRequest("RADIUS-"+UUID.randomUUID(),"OPT-1",measure,"Prova raggio");
        org.springframework.test.util.ReflectionTestUtils.setField(ticket,"originMunicipality","Napoli");
        ticket.startReview();return requests.saveAndFlush(ticket);
    }
    @Test void emptyRadiiAreDisabledAndCountsStillIncludeProvidersBeyondCurrentFilter() throws Exception {
        var ticket=radiusTicket(true);
        var result=mvc.perform(get("/requests/"+ticket.getId()).with(user(banco())).param("radiusKm","25"))
            .andExpect(status().isOk())
            .andExpect(model().attribute("radiusProviderCounts",hasEntry(5,0L)))
            .andExpect(model().attribute("radiusProviderCounts",hasEntry(10,0L)))
            .andExpect(model().attribute("radiusProviderCounts",hasEntry(25,1L)))
            .andExpect(model().attribute("radiusProviderCounts",hasEntry(50,2L)))
            .andExpect(model().attribute("radiusProviderCounts",hasEntry(75,2L)))
            .andExpect(content().string(matchesPattern("(?s).*<option(?=[^>]*value=\"5\")(?=[^>]*disabled)[^>]*>.*")))
            .andExpect(content().string(not(matchesPattern("(?s).*<option(?=[^>]*value=\"25\")(?=[^>]*disabled)[^>]*>.*"))))
            .andReturn();
        var visible=(List<?>)result.getModelAndView().getModel().get("eligibleProviders");assertEquals(1,visible.size());
        assertEquals("RADIUS-OP",((NearbyProvider)visible.getFirst()).optId());
    }
    @Test void defaultAndDirectRequestsRespectMaximum75KmAndEmptyRadiusCannotBeApplied() throws Exception {
        var ticket=radiusTicket(true);
        for(String radius:List.of("5","100")) {
            mvc.perform(get("/requests/"+ticket.getId()).with(user(banco())).param("radiusKm",radius))
                .andExpect(status().isOk()).andExpect(model().attribute("radiusKm",75.0))
                .andExpect(model().attributeExists("locationError"));
        }
        var result=mvc.perform(get("/requests/"+ticket.getId()).with(user(banco())))
            
            .andExpect(content().string(containsString("Tutta la Campania")))
            .andReturn();
        @SuppressWarnings("unchecked") var visible=(List<NearbyProvider>)result.getModelAndView().getModel().get("eligibleProviders");
        assertEquals(3,visible.size());
        assertTrue(visible.stream().anyMatch(provider->provider.optId().equals("RADIUS-FAR")));
    }
    @Test void filterIsEntirelyDisabledWhenNoProviderIsWithinRange() throws Exception {
        var ticket=radiusTicket(false);
        mvc.perform(get("/requests/"+ticket.getId()).with(user(banco())))
            .andExpect(status().isOk()).andExpect(model().attribute("hasSearchableProviders",false))
            .andExpect(content().string(matchesPattern("(?s).*<select(?=[^>]*id=\"radiusKm\")(?=[^>]*disabled)[^>]*>.*")))
            .andExpect(content().string(matchesPattern("(?s).*<button(?=[^>]*disabled)[^>]*>(?:<svg[^>]*>.*?</svg>)?Filtra</button>.*")));
    }
    @Test void organizationEditorAndLocalBoundaryAreAvailable() throws Exception {
        mvc.perform(get("/requests?section=organizations&organization=OPT-1").with(user(banco())))
            .andExpect(status().isOk()).andExpect(content().string(containsString("/requests/organizations/OPT-1/office")))
            .andExpect(content().string(containsString("Salva sede")));
        mvc.perform(get("/geo/campania.csv").with(user(banco()))).andExpect(status().isOk());
    }
}
