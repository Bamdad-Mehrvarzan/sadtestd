package com.example.demo.requests;

import com.example.demo.catalog.api.CatalogApi;
import com.example.demo.catalog.api.MeasureDto;
import com.example.demo.identity.api.CurrentUser;
import com.example.demo.identity.api.IdentityApi;
import com.example.demo.identity.api.UserRole;
import com.example.demo.providers.api.ProviderDto;
import com.example.demo.providers.api.ProvidersApi;
import com.example.demo.requests.application.RequestService;
import com.example.demo.requests.domain.ServiceRequest;
import com.example.demo.requests.domain.ServiceRequestRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.HashSet;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class RequestServiceRegressionTest {
    private ServiceRequestRepository repository;
    private IdentityApi identity;
    private CatalogApi catalog;
    private ProvidersApi providers;
    private RequestService service;

    @Test
    void requestSummariesExposeConfirmedAppointmentStageForFutureConsumers() {
        var request=new ServiceRequest("CONFIRMED-SUMMARY","OPT-1","MIS-01","");
        request.startReview();request.assignProvider("OPT-2");request.acceptAssignment();
        com.example.demo.TestAppointments.confirm(request);
        when(repository.findByOptId("OPT-1")).thenReturn(List.of(request));
        var summary=service.findVisibleRequests().getFirst();
        assertEquals(com.example.demo.requests.domain.RequestStage.APPUNTAMENTO_CONFERMATO,summary.stage());
        assertEquals(com.example.demo.requests.domain.RequestStatus.IN_PROGRAMMAZIONE,summary.status());
    }

    @Test
    void listsShowNewestRequestsFirstForAllRoles() {
        var old = new ServiceRequest("OLD", "OPT-1", "MIS-01", "");
        var recent = new ServiceRequest("NEW", "OPT-1", "MIS-01", "");
        var latest = new ServiceRequest("LATEST", "OPT-1", "MIS-01", "");
        var date = java.time.LocalDateTime.of(2026, 11, 17, 12, 0);
        org.springframework.test.util.ReflectionTestUtils.setField(old, "createdAt", date.minusDays(1));
        org.springframework.test.util.ReflectionTestUtils.setField(recent, "createdAt", date);
        org.springframework.test.util.ReflectionTestUtils.setField(latest, "createdAt", date);
        org.springframework.test.util.ReflectionTestUtils.setField(old, "id", 1L);
        org.springframework.test.util.ReflectionTestUtils.setField(recent, "id", 2L);
        org.springframework.test.util.ReflectionTestUtils.setField(latest, "id", 3L);
        var unordered = List.of(old, recent, latest);
        var expected = List.of(latest, recent, old);
        when(repository.findAll()).thenReturn(unordered);
        when(repository.findByOptId("OPT-1")).thenReturn(unordered);
        when(repository.findByAssignedProviderOptId("OPT-1")).thenReturn(unordered);
        assertEquals(expected, service.getRequestedByMe());
        assertEquals(expected, service.getAssignedToMeAsProvider());
        assertEquals(expected, service.getVisibleRequests());
        assertEquals(expected, service.getAssignedToOptAsProvider("OPT-1"));
        when(identity.getCurrentUser()).thenReturn(new CurrentUser("banco", UserRole.BANCO, "BANCO"));
        assertEquals(expected, service.getRequestedByMe());
        assertEquals(expected, service.getVisibleRequests());
        assertEquals(expected, service.getAssignedToOptAsProvider("OPT-1"));
    }

    @Test
    void shortDisplayCodeKeepsOriginalIdentifierUnchanged() {
        var request = new ServiceRequest("REQ-20261117-" + java.util.UUID.randomUUID(), "OPT-1", "MIS-01", "");
        var original = request.getCode();
        org.springframework.test.util.ReflectionTestUtils.setField(request, "id", 10L);
        assertEquals("REQ-0010", request.getDisplayCode());
        assertEquals(original, request.getCode());
        org.springframework.test.util.ReflectionTestUtils.setField(request, "id", 10001L);
        assertEquals("REQ-10001", request.getDisplayCode());
    }

    @BeforeEach
    void setUp() {
        repository = mock(ServiceRequestRepository.class);
        identity = mock(IdentityApi.class);
        catalog = mock(CatalogApi.class);
        providers = mock(ProvidersApi.class);
        service = new RequestService(repository, identity, catalog, providers);
        when(identity.getCurrentUser()).thenReturn(new CurrentUser("opt1", UserRole.OPT, "OPT-1"));
        when(catalog.findByCode("MIS-01")).thenReturn(Optional.of(new MeasureDto("MIS-01", "Pacco", "", true)));
        when(repository.save(any(ServiceRequest.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void inactiveMeasureCannotBeRequested() {
        when(catalog.findByCode("MIS-01")).thenReturn(Optional.of(new MeasureDto("MIS-01", "Pacco", "", false)));
        assertThrows(IllegalArgumentException.class, () -> service.createRequest("OPT-1", "MIS-01", "Note"));
        verify(repository, never()).save(any());
    }

    @Test
    void requesterCannotBeForgedByOpt() {
        assertEquals("OPT-1", service.createRequest("OPT-2", "MIS-01", "Note").getOptId());
    }

    @Test
    void codesRemainUniqueWhenServiceRestarts() {
        var codes = new HashSet<String>();
        for (int i = 0; i < 5; i++) {
            var restarted = new RequestService(repository, identity, catalog, providers);
            assertTrue(codes.add(restarted.createRequest("OPT-1", "MIS-01", "Note").getCode()));
        }
    }

    @Test
    void assignmentRequiresProviderAccreditedForRequestedMeasure() {
        when(identity.getCurrentUser()).thenReturn(new CurrentUser("banco", UserRole.BANCO, "BANCO"));
        var request = new ServiceRequest("REQ-1", "OPT-1", "MIS-01", "Note");
        request.startReview();
        when(repository.findById(1L)).thenReturn(Optional.of(request));
        when(providers.findByMeasure("MIS-01")).thenReturn(List.of(
                new ProviderDto("P1", "Caritas", "OPT-1", List.of("MIS-01"))));

        assertThrows(IllegalArgumentException.class, () -> service.assignProvider(1L, "OPT-2"));
        assertNull(request.getAssignedProviderOptId());
        verify(repository, never()).save(any());
        service.assignProvider(1L, "OPT-1");
        assertEquals("OPT-1", request.getAssignedProviderOptId());
    }

    @Test
    void overlongDescriptionIsRejectedBeforeSaving() {
        assertThrows(IllegalArgumentException.class,
                () -> service.createRequest("OPT-1", "MIS-01", "x".repeat(1001)));
        verify(repository, never()).save(any());
        assertDoesNotThrow(() -> service.createRequest("OPT-1", "MIS-01", "x".repeat(1000)));
    }
}
