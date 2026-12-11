package com.example.demo.requests;

import com.example.demo.requests.domain.InvalidStateTransitionException;
import com.example.demo.requests.domain.RequestStatus;
import com.example.demo.requests.domain.ServiceRequest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("QS-06: Test Transizioni di Stato delle Richieste nel Dominio")
class Qs06RequestStateTransitionsTest {

    @Test
    void longOutcomeDoesNotChangeRequestState() {
        ServiceRequest request = new ServiceRequest("REQ-LONG", "OPT-1", "MIS-01", "Note");
        request.startReview();
        var updatedAt = request.getUpdatedAt();
        assertThrows(IllegalArgumentException.class, () -> request.complete("x".repeat(1001)));
        assertThrows(IllegalArgumentException.class, () -> request.reject("x".repeat(1001)));
        assertThrows(IllegalArgumentException.class, () -> request.cancel("x".repeat(1001)));
        assertEquals(RequestStatus.IN_PROGRAMMAZIONE, request.getStatus());
        assertNull(request.getOutcomeNotes());
        assertEquals(updatedAt, request.getUpdatedAt());
    }

    @Test
    @DisplayName("Transizione lecita: da INVIATA a IN_PROGRAMMAZIONE (presa in carico del Banco)")
    void testStartReviewFromInviata() {
        ServiceRequest req = new ServiceRequest("REQ-T01", "OPT-1", "MIS-01", "Fabbisogno alimentare");
        assertEquals(RequestStatus.INVIATA, req.getStatus());

        req.startReview();
        assertEquals(RequestStatus.IN_PROGRAMMAZIONE, req.getStatus());
    }

    @Test
    @DisplayName("Regola: Assegnazione OPT erogatrice possibile solo dopo la presa in carico")
    void testAssignProviderRequiresInProgrammazione() {
        ServiceRequest req = new ServiceRequest("REQ-T01B", "OPT-1", "MIS-01", "Fabbisogno alimentare");
        // Non ancora presa in carico
        assertThrows(InvalidStateTransitionException.class, () -> req.assignProvider("OPT-2"));

        req.startReview();
        assertDoesNotThrow(() -> req.assignProvider("OPT-2"));
        assertEquals("OPT-2", req.getAssignedProviderOptId());
    }

    @Test
    @DisplayName("Passaggio non consentito QS-06: tentare di riprendere in carico una richiesta già in programmazione")
    void testCannotStartReviewIfAlreadyInProgrammazione() {
        ServiceRequest req = new ServiceRequest("REQ-T02", "OPT-1", "MIS-01", "Fabbisogno alimentare");
        req.startReview();
        assertEquals(RequestStatus.IN_PROGRAMMAZIONE, req.getStatus());

        // Stimolo QS-06: tenta un passaggio di stato non previsto
        InvalidStateTransitionException ex = assertThrows(
                InvalidStateTransitionException.class,
                req::startReview,
                "Deve lanciare InvalidStateTransitionException"
        );

        assertTrue(ex.getMessage().contains("Transizione non consentita"));
        // Misura QS-06: lo stato precedente resta invariato
        assertEquals(RequestStatus.IN_PROGRAMMAZIONE, req.getStatus());
    }

    @Test
    @DisplayName("Passaggio non consentito QS-06: completare direttamente una richiesta non ancora presa in carico")
    void testCannotCompleteFromInviata() {
        ServiceRequest req = new ServiceRequest("REQ-T03", "OPT-1", "MIS-01", "Fabbisogno alimentare");
        assertEquals(RequestStatus.INVIATA, req.getStatus());

        assertThrows(
                InvalidStateTransitionException.class,
                () -> req.complete("Chiusura immediata"),
                "Non si può completare una richiesta senza prima averla presa in carico"
        );
        assertEquals(RequestStatus.INVIATA, req.getStatus());
    }

    @Test
    @DisplayName("Transizione lecita: completare una richiesta in programmazione")
    void testCompleteFromInProgrammazione() {
        ServiceRequest req = new ServiceRequest("REQ-T04", "OPT-1", "MIS-01", "Fabbisogno alimentare");
        req.startReview();
        req.assignProvider("OPT-2");
        req.acceptAssignment();
        com.example.demo.TestAppointments.confirm(req);
        req.complete("Tutto svolto con successo");

        assertEquals(RequestStatus.COMPLETATA, req.getStatus());
        assertTrue(req.getStatus().isFinal());
    }

    @Test
    @DisplayName("Passaggio non consentito QS-06: tentare di modificare o riaprire una richiesta conclusa")
    void testCannotModifyCompletedRequest() {
        ServiceRequest req = new ServiceRequest("REQ-T05", "OPT-1", "MIS-01", "Fabbisogno alimentare");
        req.startReview();
        req.assignProvider("OPT-2");
        req.acceptAssignment();
        com.example.demo.TestAppointments.confirm(req);
        req.complete("Conclusa");

        // Tentativo di riprendere in carico
        assertThrows(InvalidStateTransitionException.class, req::startReview);
        assertEquals(RequestStatus.COMPLETATA, req.getStatus());

        // Tentativo di annullare
        assertThrows(InvalidStateTransitionException.class, () -> req.cancel("Annullamento tardivo"));
        assertEquals(RequestStatus.COMPLETATA, req.getStatus());

        // Tentativo di assegnare altro provider
        assertThrows(InvalidStateTransitionException.class, () -> req.assignProvider("OPT-3"));
        assertEquals(RequestStatus.COMPLETATA, req.getStatus());
    }

    @Test
    @DisplayName("Transizione lecita: rifiuto o annullamento di una richiesta")
    void testRejectAndCancel() {
        ServiceRequest reqReject = new ServiceRequest("REQ-T06", "OPT-1", "MIS-01", "Fabbisogno alimentare");
        reqReject.reject("Mancanza requisiti");
        assertEquals(RequestStatus.RIFIUTATA, reqReject.getStatus());
        assertTrue(reqReject.getStatus().isFinal());

        ServiceRequest reqCancel = new ServiceRequest("REQ-T07", "OPT-1", "MIS-01", "Fabbisogno alimentare");
        reqCancel.cancel("Rinuncia");
        assertEquals(RequestStatus.ANNULLATA, reqCancel.getStatus());
        assertTrue(reqCancel.getStatus().isFinal());
    }
}
