package com.example.demo;

import com.example.demo.common.security.PicusUserDetails;
import com.example.demo.identity.api.UserRole;
import com.example.demo.requests.domain.*;
import com.example.demo.requests.infrastructure.SpringDataServiceRequestRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AssignmentWorkflowTest {
    @Autowired MockMvc mvc;
    @Autowired SpringDataServiceRequestRepository repository;
    @Autowired jakarta.persistence.EntityManager entityManager;

    @Test
    void reassignmentKeepsSameTicketAndRetainsRefusalHistory() throws Exception {
        var request = pending();
        var id = request.getId();
        var code = request.getCode();
        var displayCode = request.getDisplayCode();
        var count = repository.count();
        var banco = principal(UserRole.BANCO, "BANCO");
        mvc.perform(post("/requests/" + id + "/decline-assignment")
                .with(user(principal(UserRole.OPT, "OPT-2"))).with(csrf()).param("reason", "Siamo già pieni"))
                .andExpect(flash().attributeExists("successMessage"));
        mvc.perform(post("/requests/" + id + "/assign-provider").with(user(banco)).with(csrf())
                .param("providerOptId", "OPT-04"))
                .andExpect(redirectedUrl("/requests/" + id));
        repository.flush();
        entityManager.clear();
        var loaded = repository.findById(id).orElseThrow();
        assertEquals(count, repository.count());
        assertEquals(code, loaded.getCode());
        assertEquals(displayCode, loaded.getDisplayCode());
        assertEquals(AssignmentStatus.IN_ATTESA, loaded.getAssignmentStatus());
        assertEquals("OPT-04", loaded.getAssignedProviderOptId());
        assertTrue(loaded.getAssignmentHistory().stream().anyMatch(e -> "OPT-2".equals(e.getProviderOptId())
                && "Siamo già pieni".equals(e.getNotes())));
        mvc.perform(get("/requests/" + id).with(user(banco)))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Storico delle attività")))
                .andExpect(content().string(containsString("Croce Solidale")))
                .andExpect(content().string(containsString("Ambulatorio Popolare Medico Solidale")))
                .andExpect(content().string(containsString("Siamo già pieni")));
    }

    @Test
    void bancoCanRevokeAcceptedAssignmentAndReuseTicket() throws Exception {
        var request = pending();
        request.acceptAssignment();
        var id = request.getId();
        var code = request.getCode();
        var banco = principal(UserRole.BANCO, "BANCO");
        mvc.perform(post("/requests/" + id + "/revoke-assignment")
                .with(user(principal(UserRole.OPT, "OPT-1"))).with(csrf()).param("reason", "Non autorizzato"))
                .andExpect(flash().attributeExists("errorMessage"));
        assertEquals(AssignmentStatus.ACCETTATO, request.getAssignmentStatus());
        mvc.perform(post("/requests/" + id + "/revoke-assignment").with(user(banco)).with(csrf())
                .param("reason", "Cambio disponibilità concordato"))
                .andExpect(flash().attributeExists("successMessage"));
        assertEquals(RequestStatus.IN_PROGRAMMAZIONE, request.getStatus());
        assertNull(request.getAssignedProviderOptId());
        assertEquals(AssignmentStatus.NON_ASSEGNATO, request.getAssignmentStatus());
        assertThrows(InvalidStateTransitionException.class, () -> request.complete("Non consentito"));
        mvc.perform(post("/requests/" + id + "/assign-provider").with(user(banco)).with(csrf())
                .param("providerOptId", "OPT-04")).andExpect(flash().attributeExists("successMessage"));
        assertEquals(code, request.getCode());
        assertEquals(id, request.getId());
        assertEquals(AssignmentStatus.IN_ATTESA, request.getAssignmentStatus());
        assertTrue(request.getAssignmentHistory().stream().anyMatch(e -> "Revocato dal Banco".equals(e.getAction())
                && "OPT-2".equals(e.getProviderOptId()) && "Cambio disponibilità concordato".equals(e.getNotes())));
    }

    @Test
    void legacyRefusalIsPreservedAndFinalTicketsCannotBeReassigned() {
        var request = new ServiceRequest("LEGACY", "OPT-1", "MIS-03", "");
        request.startReview();
        org.springframework.test.util.ReflectionTestUtils.setField(request, "assignedProviderOptId", "OPT-2");
        org.springframework.test.util.ReflectionTestUtils.setField(request, "assignmentStatus", AssignmentStatus.RIFIUTATO);
        org.springframework.test.util.ReflectionTestUtils.setField(request, "providerResponseNotes", "Motivo preesistente");
        request.assignProvider("OPT-04");
        assertEquals("Motivo preesistente", request.getAssignmentHistory().get(0).getNotes());
        assertThrows(InvalidStateTransitionException.class, () -> request.assignProvider("OPT-04"));
        assertThrows(IllegalArgumentException.class, () -> request.revokeAssignment(" "));
        request.reject("Chiusura definitiva");
        assertThrows(InvalidStateTransitionException.class, () -> request.assignProvider("OPT-2"));
        assertThrows(InvalidStateTransitionException.class, () -> request.revokeAssignment("Revoca tardiva"));
    }

    @Test
    void responseIsPersistedAndLegacyCompletedRequestsRemainCompleted() throws Exception {
        var request = pending();
        var id = request.getId();
        mvc.perform(post("/requests/" + id + "/accept-assignment")
                .with(user(principal(UserRole.OPERATORE, "OPT-2"))).with(csrf()))
                .andExpect(flash().attributeExists("successMessage"));
        repository.flush();
        entityManager.clear();
        var loaded = repository.findById(id).orElseThrow();
        assertEquals(AssignmentStatus.ACCETTATO, loaded.getAssignmentStatus());
        assertEquals(RequestStatus.IN_PROGRAMMAZIONE, loaded.getStatus());
        loaded.assignProvider("OPT-04", "Cambio concordato con il destinatario");
        loaded.declineAssignment("Non disponibile");
        repository.flush();
        entityManager.clear();
        loaded = repository.findById(id).orElseThrow();
        assertEquals(AssignmentStatus.RIFIUTATO, loaded.getAssignmentStatus());
        assertEquals("Non disponibile", loaded.getProviderResponseNotes());

        org.springframework.test.util.ReflectionTestUtils.setField(loaded, "assignmentStatus", null);
        org.springframework.test.util.ReflectionTestUtils.setField(loaded, "status", RequestStatus.COMPLETATA);
        assertEquals(AssignmentStatus.ACCETTATO, loaded.getAssignmentStatus());
        assertEquals("Completata", loaded.getProgressLabel());
        org.springframework.test.util.ReflectionTestUtils.setField(loaded, "status", RequestStatus.IN_PROGRAMMAZIONE);
        assertEquals(AssignmentStatus.IN_ATTESA, loaded.getAssignmentStatus());
    }

    @Test
    void changingActiveProviderRequiresReasonAndPreservesTicketAndHistory() throws Exception {
        for (boolean accepted : new boolean[]{false, true}) {
            var request = pending();
            if (accepted) request.acceptAssignment();
            var id = request.getId();
            var code = request.getCode();
            var count = repository.count();
            var historySize = request.getAssignmentHistory().size();
            for (String reason : new String[]{"", "  ", "x".repeat(1001)}) {
                mvc.perform(post("/requests/" + id + "/assign-provider")
                        .with(user(principal(UserRole.BANCO, "BANCO"))).with(csrf())
                        .param("providerOptId", "OPT-04").param("reason", reason))
                        .andExpect(flash().attributeExists("errorMessage"));
                assertEquals("OPT-2", request.getAssignedProviderOptId());
                assertEquals(historySize, request.getAssignmentHistory().size());
            }
            mvc.perform(get("/requests/" + id).with(user(principal(UserRole.BANCO, "BANCO"))))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("Motivo del cambio")));
            mvc.perform(post("/requests/" + id + "/assign-provider")
                    .with(user(principal(UserRole.BANCO, "BANCO"))).with(csrf())
                    .param("providerOptId", "OPT-04").param("reason", "  Disponibilità concordata  "))
                    .andExpect(flash().attributeExists("successMessage"));
            repository.flush();
            entityManager.clear();
            var saved = repository.findById(id).orElseThrow();
            assertEquals(code, saved.getCode());
            assertEquals(count, repository.count());
            assertEquals("OPT-04", saved.getAssignedProviderOptId());
            assertEquals(AssignmentStatus.IN_ATTESA, saved.getAssignmentStatus());
            assertTrue(saved.getAssignmentHistory().stream().anyMatch(e ->
                    "Sostituito dal Banco".equals(e.getAction()) && "OPT-2".equals(e.getProviderOptId())
                            && "Disponibilità concordata".equals(e.getNotes())));
        }
    }

    private ServiceRequest pending() {
        var request = new ServiceRequest("TEST-" + UUID.randomUUID(), "OPT-1", "MIS-03", "Fabbisogno");
        request.startReview();
        request.assignProvider("OPT-2");
        return repository.saveAndFlush(request);
    }

    private PicusUserDetails principal(UserRole role, String org) {
        return new PicusUserDetails("test", "", role, org);
    }

    @Test
    void optAndOperatorCanAcceptWithoutCompletingRequest() throws Exception {
        for (var role : new UserRole[]{UserRole.OPT, UserRole.OPERATORE}) {
            var request = pending();
            var recipient = principal(role, "OPT-2");
            mvc.perform(get("/requests/" + request.getId()).with(user(recipient)))
                    .andExpect(status().isOk()).andExpect(content().string(containsString("Accetta incarico")))
                    .andExpect(content().string(containsString("Rifiuta incarico")));
            mvc.perform(post("/requests/" + request.getId() + "/accept-assignment").with(user(recipient)).with(csrf()))
                    .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("successMessage"));
            repository.flush();
            assertEquals(AssignmentStatus.ACCETTATO, request.getAssignmentStatus());
            assertEquals(RequestStatus.IN_PROGRAMMAZIONE, request.getStatus());
            mvc.perform(get("/requests/" + request.getId()).with(user(recipient)))
                    .andExpect(content().string(not(containsString("Accetta incarico</button>"))));
            TestAppointments.confirm(request);
            mvc.perform(post("/requests/" + request.getId() + "/complete")
                    .with(user(principal(UserRole.BANCO, "BANCO"))).with(csrf()).param("outcomeNotes", "Servizio erogato"))
                    .andExpect(flash().attributeExists("successMessage"));
            assertEquals(RequestStatus.COMPLETATA, request.getStatus());
        }
    }

    @Test
    void refusalIsVisibleToBancoAndAllowsReassignment() throws Exception {
        for (var role : new UserRole[]{UserRole.OPT, UserRole.OPERATORE}) {
            var request = pending();
            mvc.perform(post("/requests/" + request.getId() + "/decline-assignment")
                    .with(user(principal(role, "OPT-2"))).with(csrf()).param("reason", "Nessuna disponibilità"))
                    .andExpect(flash().attributeExists("successMessage"));
            repository.flush();
            assertEquals(AssignmentStatus.RIFIUTATO, request.getAssignmentStatus());
            assertEquals(RequestStatus.IN_PROGRAMMAZIONE, request.getStatus());
            var banco = principal(UserRole.BANCO, "BANCO");
            mvc.perform(get("/requests/" + request.getId()).with(user(banco)))
                    .andExpect(status().isOk()).andExpect(content().string(containsString("Nessuna disponibilità")))
                    .andExpect(result -> {
                        var recipient = (com.example.demo.organizations.api.OrganizationDto)
                                result.getModelAndView().getModel().get("assignmentRecipient");
                        assertEquals("OPT-2", recipient.id());
                        assertEquals("Croce Solidale", recipient.name());
                        assertEquals("OPT", recipient.type());
                    })
                    .andExpect(content().string(containsString("Rifiutato da:")))
                    .andExpect(content().string(containsString("Croce Solidale</strong>")))
                    .andExpect(content().string(not(containsString("Completa e Comunica Esito</button>"))));
            mvc.perform(post("/requests/" + request.getId() + "/assign-provider").with(user(banco)).with(csrf())
                    .param("providerOptId", "OPT-04")).andExpect(flash().attributeExists("successMessage"));
            assertEquals("OPT-04", request.getAssignedProviderOptId());
            assertEquals(AssignmentStatus.IN_ATTESA, request.getAssignmentStatus());
            assertNull(request.getProviderResponseNotes());
            mvc.perform(post("/requests/" + request.getId() + "/accept-assignment")
                    .with(user(principal(role, "OPT-2"))).with(csrf())).andExpect(flash().attributeExists("errorMessage"));
            assertEquals(AssignmentStatus.IN_ATTESA, request.getAssignmentStatus());
        }
    }

    @Test
    void onlyRecipientCanRespondAndBancoCannotCompletePendingAssignment() throws Exception {
        var request = pending();
        for (var actor : new PicusUserDetails[]{principal(UserRole.OPT, "OPT-1"),
                principal(UserRole.OPERATORE, "OPT-04"), principal(UserRole.BANCO, "BANCO")}) {
            for (var action : new String[]{"accept-assignment", "decline-assignment"}) {
                mvc.perform(post("/requests/" + request.getId() + "/" + action).with(user(actor)).with(csrf())
                        .param("reason", "Rifiuto non autorizzato"))
                        .andExpect(flash().attributeExists("errorMessage"));
                assertEquals(AssignmentStatus.IN_ATTESA, request.getAssignmentStatus());
            }
        }
        mvc.perform(post("/requests/" + request.getId() + "/complete")
                .with(user(principal(UserRole.BANCO, "BANCO"))).with(csrf()))
                .andExpect(flash().attributeExists("errorMessage"));
        assertEquals(RequestStatus.IN_PROGRAMMAZIONE, request.getStatus());
        mvc.perform(post("/requests/" + request.getId() + "/accept-assignment")
                .with(user(principal(UserRole.OPT, "OPT-2"))))
                .andExpect(status().is3xxRedirection());
        assertEquals(AssignmentStatus.IN_ATTESA, request.getAssignmentStatus());
    }

    @Test
    void invalidReasonsAndRepeatedAnswersCannotChangeAssignment() {
        var request = pending();
        assertThrows(IllegalArgumentException.class, () -> request.declineAssignment(" "));
        assertThrows(IllegalArgumentException.class, () -> request.declineAssignment("x".repeat(1001)));
        assertEquals(AssignmentStatus.IN_ATTESA, request.getAssignmentStatus());
        request.declineAssignment("Non disponibile");
        assertThrows(InvalidStateTransitionException.class, request::acceptAssignment);
        assertThrows(InvalidStateTransitionException.class, () -> request.complete("Esito"));
        request.assignProvider("OPT-04");
        request.acceptAssignment();
        assertThrows(InvalidStateTransitionException.class, request::acceptAssignment);
        assertThrows(InvalidStateTransitionException.class, () -> request.declineAssignment("Troppo tardi"));
        TestAppointments.confirm(request);
        request.complete("Erogato");
        assertThrows(InvalidStateTransitionException.class, request::acceptAssignment);
    }
}
