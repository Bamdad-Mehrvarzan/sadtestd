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
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("QS-01: Test Isolamento dei Dati tra OPT e Controllo Ruoli")
class Qs01OptDataIsolationTest {

    private InMemoryServiceRequestRepository repository;
    private StubIdentityApi identityApi;
    private StubCatalogApi catalogApi;
    private StubProvidersApi providersApi;
    private RequestService requestService;

    @BeforeEach
    void setUp() {
        repository = new InMemoryServiceRequestRepository();
        identityApi = new StubIdentityApi();
        catalogApi = new StubCatalogApi();
        providersApi = new StubProvidersApi();
        requestService = new RequestService(repository, identityApi, catalogApi, providersApi);

        // Pre-carica due richieste anonime: una di OPT-1 e una di OPT-2
        ServiceRequest reqOpt1 = new ServiceRequest("REQ-01", "OPT-1", "MIS-01", "Fabbisogno alimentare nucleo 3 persone");
        ServiceRequest reqOpt2 = new ServiceRequest("REQ-02", "OPT-2", "MIS-01", "Fabbisogno alimentare nucleo 1 persona");
        repository.save(reqOpt1);
        repository.save(reqOpt2);
    }

    @Test
    @DisplayName("QS-01: Utente OPT-1 vede le richieste inviate dalla propria OPT")
    void testOptUserSeesOnlyOwnRequests() {
        identityApi.setCurrentUser(new CurrentUser("user_opt1", UserRole.OPT, "OPT-1"));

        List<ServiceRequest> visible = requestService.getRequestedByMe();

        assertEquals(1, visible.size());
        assertEquals("OPT-1", visible.get(0).getOptId());
        assertEquals("REQ-01", visible.get(0).getCode());
    }

    @Test
    @DisplayName("Figura Operatore: consulta e riceve le richieste della propria OPT ma NON può generare nuove richieste")
    void testOperatoreCannotCreateRequests() {
        identityApi.setCurrentUser(new CurrentUser("operatore_opt1", UserRole.OPERATORE, "OPT-1"));

        // Può consultare e ricevere
        List<ServiceRequest> visible = requestService.getRequestedByMe();
        assertEquals(1, visible.size());

        // Non può generare richieste
        assertThrows(AccessDeniedException.class, () ->
                requestService.createRequest("OPT-1", "MIS-01", "Richiesta da operatore bloccata")
        );
    }

    @Test
    @DisplayName("QS-01: Utente OPT-1 tenta accesso diretto a richiesta estranea di OPT-2 -> Accesso Negato al 100%")
    void testDirectAccessToUnrelatedOptIsDenied() {
        identityApi.setCurrentUser(new CurrentUser("user_opt1", UserRole.OPT, "OPT-1"));

        Long reqOpt2Id = repository.findAll().stream()
                .filter(r -> r.getOptId().equals("OPT-2"))
                .findFirst()
                .orElseThrow()
                .getId();

        AccessDeniedException ex = assertThrows(
                AccessDeniedException.class,
                () -> requestService.getRequestById(reqOpt2Id),
                "Deve lanciare AccessDeniedException bloccando il tentativo non autorizzato"
        );

        assertTrue(ex.getMessage().contains("Accesso negato [QS-01]"));
    }

    @Test
    @DisplayName("Comunicazione incarico: l'OPT assegnata come erogatrice dal Banco riceve e visualizza l'incarico")
    void testOptErogatriceSeesAndCanAccessAssignedTask() {
        // Il Banco assegna la richiesta di OPT-2 a OPT-1 come erogatrice
        ServiceRequest reqOpt2 = repository.findAll().stream()
                .filter(r -> r.getOptId().equals("OPT-2"))
                .findFirst()
                .orElseThrow();
        reqOpt2.startReview();
        reqOpt2.assignProvider("OPT-1");
        repository.save(reqOpt2);

        // Ora l'utente di OPT-1 accede a PICUS
        identityApi.setCurrentUser(new CurrentUser("user_opt1", UserRole.OPT, "OPT-1"));

        // 1. Verifica che compaia tra gli incarichi assegnati dal Banco
        List<ServiceRequest> assigned = requestService.getAssignedToMeAsProvider();
        assertEquals(1, assigned.size());
        assertEquals("REQ-02", assigned.get(0).getCode());

        // 2. Verifica che OPT-1 possa consultare i dettagli dell'incarico
        assertDoesNotThrow(() -> requestService.getRequestById(reqOpt2.getId()));

        // 3. Una terza OPT estranea (OPT-3) viene comunque bloccata (QS-01)
        identityApi.setCurrentUser(new CurrentUser("user_opt3", UserRole.OPT, "OPT-3"));
        assertThrows(AccessDeniedException.class, () -> requestService.getRequestById(reqOpt2.getId()));
    }

    @Test
    @DisplayName("Regola Ruoli: l'OPT richiedente NON può prendere in carico la richiesta (spetta solo al Banco)")
    void testOptCannotStartReview() {
        identityApi.setCurrentUser(new CurrentUser("user_opt1", UserRole.OPT, "OPT-1"));

        AccessDeniedException ex = assertThrows(
                AccessDeniedException.class,
                () -> requestService.startReview(1L),
                "L'OPT richiedente non può modificare lo stato né prendere in carico la richiesta"
        );

        assertTrue(ex.getMessage().contains("solo l'incaricato del Banco"));
    }

    @Test
    @DisplayName("Regola Ruoli: solo il Banco può prendere in carico e completare la richiesta")
    void testBancoCanReviewAndComplete() {
        identityApi.setCurrentUser(new CurrentUser("admin_banco", UserRole.BANCO, "BANCO"));

        assertDoesNotThrow(() -> requestService.startReview(1L));
        assertDoesNotThrow(() -> requestService.assignProvider(1L, "OPT-2"));
        identityApi.setCurrentUser(new CurrentUser("user_opt2", UserRole.OPT, "OPT-2"));
        assertDoesNotThrow(() -> requestService.acceptAssignment(1L));
        identityApi.setCurrentUser(new CurrentUser("admin_banco", UserRole.BANCO, "BANCO"));
        com.example.demo.TestAppointments.confirm(repository.findById(1L).orElseThrow());
        assertDoesNotThrow(() -> requestService.complete(1L, "Completata con successo"));

        ServiceRequest updated = repository.findById(1L).orElseThrow();
        assertEquals(com.example.demo.requests.domain.RequestStatus.COMPLETATA, updated.getStatus());
        assertEquals("OPT-2", updated.getAssignedProviderOptId());
    }

    @Test
    @DisplayName("Regola Ruoli: solo il Banco può eliminare le richieste dal database")
    void testOnlyBancoCanDeleteRequest() {
        // Un'OPT non può cancellare la richiesta
        identityApi.setCurrentUser(new CurrentUser("user_opt1", UserRole.OPT, "OPT-1"));
        assertThrows(AccessDeniedException.class, () -> requestService.deleteRequest(1L));

        // Il Banco può cancellarla definitivamente
        identityApi.setCurrentUser(new CurrentUser("admin_banco", UserRole.BANCO, "BANCO"));
        assertDoesNotThrow(() -> requestService.deleteRequest(1L));
        assertTrue(repository.findById(1L).isEmpty());
    }

    @Test
    @DisplayName("QS-01: Incaricato del BANCO ha accesso globale alle richieste di tutte le OPT")
    void testBancoCanAccessAllRequests() {
        identityApi.setCurrentUser(new CurrentUser("admin_banco", UserRole.BANCO, "BANCO"));

        List<ServiceRequest> visible = requestService.getVisibleRequests();
        assertEquals(2, visible.size(), "Il Banco deve poter vedere tutte le richieste");
    }

    // --- Stub Classes ---

    static class StubIdentityApi implements IdentityApi {
        private CurrentUser currentUser;

        public void setCurrentUser(CurrentUser currentUser) {
            this.currentUser = currentUser;
        }

        @Override
        public CurrentUser getCurrentUser() {
            return currentUser;
        }

        @Override
        public Optional<CurrentUser> findCurrentUser() {
            return Optional.ofNullable(currentUser);
        }
    }

    static class StubCatalogApi implements CatalogApi {
        @Override
        public List<MeasureDto> findActiveMeasures() {
            return List.of(new MeasureDto("MIS-01", "Pacco", "Desc", true));
        }

        @Override
        public Optional<MeasureDto> findByCode(String code) {
            if ("MIS-01".equals(code)) {
                return Optional.of(new MeasureDto("MIS-01", "Pacco", "Desc", true));
            }
            return Optional.empty();
        }
    }

    static class StubProvidersApi implements ProvidersApi {
        @Override
        public List<ProviderDto> findAllProviders() {
            return List.of(new ProviderDto("P1", "Erogatore 1", "OPT-1", List.of("MIS-01")));
        }

        @Override
        public List<ProviderDto> findByMeasure(String measureCode) {
            return List.of(
                    new ProviderDto("P1", "Erogatore 1", "OPT-1", List.of("MIS-01")),
                    new ProviderDto("P2", "Erogatore 2", "OPT-2", List.of("MIS-01")));
        }

        @Override
        public Optional<ProviderDto> findById(String id) {
            return Optional.of(new ProviderDto("P1", "Erogatore 1", "OPT-1", List.of("MIS-01")));
        }
    }

    static class InMemoryServiceRequestRepository implements ServiceRequestRepository {
        private final List<ServiceRequest> list = new ArrayList<>();
        private long idGen = 1;

        @Override
        public ServiceRequest save(ServiceRequest request) {
            if (request.getId() == null) {
                try {
                    var idField = ServiceRequest.class.getDeclaredField("id");
                    idField.setAccessible(true);
                    idField.set(request, idGen++);
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            }
            list.removeIf(r -> r.getId().equals(request.getId()));
            list.add(request);
            return request;
        }

        @Override
        public Optional<ServiceRequest> findById(Long id) {
            return list.stream().filter(r -> r.getId().equals(id)).findFirst();
        }

        @Override
        public Optional<ServiceRequest> findByCode(String code) {
            return list.stream().filter(r -> r.getCode().equalsIgnoreCase(code)).findFirst();
        }

        @Override
        public List<ServiceRequest> findAll() {
            return new ArrayList<>(list);
        }

        @Override
        public List<ServiceRequest> findByOptId(String optId) {
            return list.stream().filter(r -> r.getOptId().equalsIgnoreCase(optId)).toList();
        }

        @Override
        public List<ServiceRequest> findByAssignedProviderOptId(String assignedProviderOptId) {
            return list.stream()
                    .filter(r -> assignedProviderOptId.equalsIgnoreCase(r.getAssignedProviderOptId()))
                    .toList();
        }

        @Override
        public void deleteById(Long id) {
            list.removeIf(r -> r.getId().equals(id));
        }
    }
}
