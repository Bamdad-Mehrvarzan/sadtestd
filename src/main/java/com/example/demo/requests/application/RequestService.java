package com.example.demo.requests.application;

import com.example.demo.catalog.api.CatalogApi;
import com.example.demo.catalog.api.MeasureDto;
import com.example.demo.identity.api.CurrentUser;
import com.example.demo.identity.api.IdentityApi;
import com.example.demo.providers.api.ProvidersApi;
import com.example.demo.requests.api.RequestSummaryDto;
import com.example.demo.requests.api.RequestsApi;
import com.example.demo.requests.domain.ServiceRequest;
import com.example.demo.requests.domain.ServiceRequestRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.Comparator;
import com.example.demo.common.events.RequestWorkflowEvent;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.beans.factory.annotation.Autowired;
import static com.example.demo.common.events.RequestWorkflowEvent.Kind.*;

@Service
@Transactional
public class RequestService implements RequestsApi {

    private final ServiceRequestRepository repository;
    private final IdentityApi identityApi;
    private final CatalogApi catalogApi;
    private final ProvidersApi providersApi;
    private ApplicationEventPublisher workflowEvents;
    @Autowired
    public void setWorkflowEvents(ApplicationEventPublisher publisher) { this.workflowEvents=publisher; }
    private void notifyWorkflow(ServiceRequest request, RequestWorkflowEvent.Kind kind, String previousProvider) {
        if(workflowEvents==null || request==null)return;
        var appointment=request.getAppointment();
        workflowEvents.publishEvent(new RequestWorkflowEvent(kind,request.getId(),request.getDisplayCode(),
                request.getOptId(),request.getAssignedProviderOptId(),previousProvider,
                appointment==null?null:appointment.getScheduledAt(),appointment==null?null:appointment.getMode().getLabel()));
    }


    public RequestService(ServiceRequestRepository repository,
                          IdentityApi identityApi,
                          CatalogApi catalogApi,
                          ProvidersApi providersApi) {
        this.repository = repository;
        this.identityApi = identityApi;
        this.catalogApi = catalogApi;
        this.providersApi = providersApi;
    }

    @Transactional(readOnly = true)
    public List<ServiceRequest> getVisibleRequests() {
        CurrentUser currentUser = identityApi.getCurrentUser();

        if (currentUser.isBanco()) {
            return newestFirst(repository.findAll());
        } else {
            // Un'OPT o un suo operatore vede le richieste della propria organizzazione
            List<ServiceRequest> myRequests = new ArrayList<>(repository.findByOptId(currentUser.organizationId()));
            List<ServiceRequest> assignedToMe = repository.findByAssignedProviderOptId(currentUser.organizationId());
            for (ServiceRequest req : assignedToMe) {
                if (!myRequests.contains(req)) {
                    myRequests.add(req);
                }
            }
            return newestFirst(myRequests);
        }
    }

    @Transactional(readOnly = true)
    public List<ServiceRequest> getRequestedByMe() {
        CurrentUser currentUser = identityApi.getCurrentUser();
        if (currentUser.isBanco()) {
            return newestFirst(repository.findAll());
        }
        return newestFirst(repository.findByOptId(currentUser.organizationId()));
    }

    @Transactional(readOnly = true)
    public List<ServiceRequest> getAssignedToMeAsProvider() {
        CurrentUser currentUser = identityApi.getCurrentUser();
        if (currentUser.isBanco()) {
            return List.of();
        }
        return newestFirst(repository.findByAssignedProviderOptId(currentUser.organizationId()));
    }

    @Transactional(readOnly = true)
    public List<ServiceRequest> getAssignedToOptAsProvider(String optId) {
        CurrentUser currentUser = identityApi.getCurrentUser();
        if (currentUser.isBanco()) {
            return newestFirst(repository.findByAssignedProviderOptId(optId));
        } else if (currentUser.hasOptAccess() && currentUser.organizationId().equalsIgnoreCase(optId)) {
            return newestFirst(repository.findByAssignedProviderOptId(optId));
        }
        throw new AccessDeniedException("Accesso negato [QS-01]: non autorizzato a consultare gli incarichi di un'altra OPT.");
    }

    @Transactional(readOnly = true)
    public boolean isMeasureInUse(String measureCode) {
        return repository.findAll().stream()
                .anyMatch(r -> r.getMeasureCode().equalsIgnoreCase(measureCode));
    }

    private static List<ServiceRequest> newestFirst(List<ServiceRequest> requests) {
        return requests.stream().sorted(
                Comparator.comparing(ServiceRequest::getCreatedAt,
                        Comparator.nullsLast(Comparator.reverseOrder()))
                        .thenComparing(ServiceRequest::getId,
                                Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
    }

    @Transactional(readOnly = true)
    public ServiceRequest getRequestById(Long id) {
        CurrentUser currentUser = identityApi.getCurrentUser();
        ServiceRequest request = repository.findById(id)
                .orElseThrow(() -> new RequestNotFoundException("Richiesta con ID " + id + " non trovata."));

        // Controllo per accesso diretto (ADR 5 - QS-01):
        // Un'OPT o un suo operatore può accedere SOLO se appartiene all'OPT richiedente OPPURE all'OPT erogatrice assegnata.
        // Se un utente di un'altra OPT tenta l'accesso (anche via link diretto), l'accesso viene bloccato al 100%.
        if (currentUser.hasOptAccess()) {
            boolean isRequester = request.getOptId().equalsIgnoreCase(currentUser.organizationId());
            boolean isAssignedProvider = currentUser.organizationId().equalsIgnoreCase(request.getAssignedProviderOptId());

            if (!isRequester && !isAssignedProvider) {
                throw new AccessDeniedException(
                        "Accesso negato [QS-01]: L'organizzazione '" + currentUser.organizationId() +
                        "' non è né la richiedente né l'erogatrice incaricata per questa richiesta."
                );
            }
        }

        return request;
    }

    /**
     * Invio nuova richiesta da parte dell'OPT richiedente (GRA-US1).
     * Gli utenti con ruolo OPERATORE non possono generare nuove richieste.
     */
    public ServiceRequest createRequest(String optIdParam, String measureCode, String description) {
        return createRequest(optIdParam, measureCode, description, "SINGOLO", 1, null);
    }

    /**
     * Invio nuova richiesta specificando tipologia beneficiario, numero componenti e comune di origine.
     */
    public ServiceRequest createRequest(String optIdParam, String measureCode, String description,
                                        String beneficiaryType, Integer peopleCount, String originMunicipality) {
        return createRequest(optIdParam,measureCode,description,beneficiaryType,peopleCount,originMunicipality,
                com.example.demo.appointments.domain.AppointmentAvailability.empty());
    }

    public ServiceRequest createRequest(String optIdParam, String measureCode, String description,
            String beneficiaryType, Integer peopleCount, String originMunicipality,
            com.example.demo.appointments.domain.AppointmentAvailability preferences) {
        return createRequestInternal(optIdParam,measureCode,description,beneficiaryType,peopleCount,originMunicipality,preferences,null);
    }

    public ServiceRequest createRequest(String optIdParam,String measureCode,String description,String beneficiaryType,
            Integer peopleCount,String originMunicipality,com.example.demo.appointments.domain.AppointmentAvailability preferences,
            String phone,String email){
        var contact=new com.example.demo.requests.domain.AssistedContact(phone,email);
        return createRequestInternal(optIdParam,measureCode,description,beneficiaryType,peopleCount,originMunicipality,preferences,contact);
    }

    private ServiceRequest createRequestInternal(String optIdParam,String measureCode,String description,String beneficiaryType,
            Integer peopleCount,String originMunicipality,com.example.demo.appointments.domain.AppointmentAvailability preferences,
            com.example.demo.requests.domain.AssistedContact contact){
        CurrentUser currentUser = identityApi.getCurrentUser();

        if (currentUser.isOperatore()) {
            throw new AccessDeniedException("Operazione non consentita: la figura dell'Operatore non può generare nuove richieste, abilitata solo alla consultazione e ricezione.");
        }

        // ADR 5: L'OPT richiedente è SEMPRE ricavata dall'utente autenticato
        String targetOptId;
        if (currentUser.isOpt()) {
            targetOptId = currentUser.organizationId();
        } else {
            targetOptId = (optIdParam != null && !optIdParam.isBlank()) ? optIdParam : "OPT-1";
        }

        // Verifica validità della misura dal catalogo (CAT-US1)
        catalogApi.findByCode(measureCode)
                .filter(MeasureDto::active)
                .orElseThrow(() -> new IllegalArgumentException("Misura non valida o non attiva nel catalogo: " + measureCode));

        // Non dipende dalla memoria del processo: evita duplicati dopo un riavvio.
        String code = "REQ-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd")) + "-" + UUID.randomUUID();

        // Normalizzazione dati beneficiario
        String type = "NUCLEO_FAMILIARE".equalsIgnoreCase(beneficiaryType) ? "NUCLEO_FAMILIARE" : "SINGOLO";
        int count = "NUCLEO_FAMILIARE".equals(type) ? (peopleCount != null && peopleCount >= 2 ? peopleCount : 2) : 1;
        String municipality = (originMunicipality != null && !originMunicipality.isBlank()) ? originMunicipality.trim() : null;

        // Recapiti separati dal fabbisogno.
        ServiceRequest request = new ServiceRequest(code, targetOptId, measureCode, description, type, count, municipality);
        request.setRequesterAppointmentPreferences(preferences);
        request.setAssistedContact(contact);
        var saved=repository.save(request);
        notifyWorkflow(saved,REQUEST_CREATED,null);
        return saved;
    }

    /**
     * Presa in carico della richiesta (GRA-US2). Riservata al Banco.
     */
    public void startReview(Long id) {
        CurrentUser currentUser = identityApi.getCurrentUser();
        if (!currentUser.isBanco()) {
            throw new AccessDeniedException("Operazione non consentita: solo l'incaricato del Banco può prendere in carico la richiesta.");
        }

        ServiceRequest request = repository.findById(id)
                .orElseThrow(() -> new RequestNotFoundException("Richiesta non trovata: " + id));

        request.startReview();
        repository.save(request);
        notifyWorkflow(request,REQUEST_STARTED,null);
    }

    /**
     * Assegnazione OPT erogatrice idonea individuata dal Banco (GRA-US3, GRA-US4).
     * Riservata al Banco.
     */
    public void assignProvider(Long id, String providerOptId) {
        assignProvider(id, providerOptId, null);
    }

    public void assignProvider(Long id, String providerOptId, String reason) {
        CurrentUser currentUser = identityApi.getCurrentUser();
        if (!currentUser.isBanco()) {
            throw new AccessDeniedException("Operazione non consentita: solo l'incaricato del Banco può assegnare un'OPT erogatrice.");
        }

        ServiceRequest request = repository.findById(id)
                .orElseThrow(() -> new RequestNotFoundException("Richiesta non trovata: " + id));

        if (providerOptId == null || providersApi.findByMeasure(request.getMeasureCode()).stream()
                .noneMatch(provider -> provider.optId().equalsIgnoreCase(providerOptId))) {
            throw new IllegalArgumentException("L'erogatore selezionato non è abilitato alla misura richiesta.");
        }
        String previousProvider=request.getAssignedProviderOptId();
        request.assignProvider(providerOptId, reason);
        repository.save(request);
        notifyWorkflow(request,ASSIGNED,previousProvider);
    }

    /**
     * Chiusura con completamento e comunicazione esito (GRA-US10). Riservata al Banco.
     */
    public void complete(Long id, String outcomeNotes) {
        CurrentUser currentUser = identityApi.getCurrentUser();
        if (!currentUser.isBanco()) {
            throw new AccessDeniedException("Operazione non consentita: solo l'incaricato del Banco può completare la richiesta.");
        }

        ServiceRequest request = repository.findById(id)
                .orElseThrow(() -> new RequestNotFoundException("Richiesta non trovata: " + id));

        request.complete(outcomeNotes);
        repository.save(request);
        notifyWorkflow(request,COMPLETED,null);
    }

    public void acceptAssignment(Long id) {
        acceptAssignment(id,com.example.demo.appointments.domain.AppointmentAvailability.empty());
    }

    public void acceptAssignment(Long id, com.example.demo.appointments.domain.AppointmentAvailability availability) {
        ServiceRequest request = requireAssignedRecipient(id);
        request.acceptAssignment(availability);
        repository.save(request);
        notifyWorkflow(request,ACCEPTED,null);
    }

    public void revokeAssignment(Long id, String reason) {
        if (!identityApi.getCurrentUser().isBanco()) {
            throw new AccessDeniedException("Solo il Banco può revocare un incarico.");
        }
        ServiceRequest request = repository.findById(id)
                .orElseThrow(() -> new RequestNotFoundException("Richiesta non trovata: " + id));
        String previousProvider=request.getAssignedProviderOptId();
        request.revokeAssignment(reason);
        repository.save(request);
        notifyWorkflow(request,REVOKED,previousProvider);
    }

    public void declineAssignment(Long id, String reason) {
        ServiceRequest request = requireAssignedRecipient(id);
        request.declineAssignment(reason);
        repository.save(request);
        notifyWorkflow(request,DECLINED,null);
    }

    private ServiceRequest requireAssignedRecipient(Long id) {
        CurrentUser user = identityApi.getCurrentUser();
        ServiceRequest request = getRequestById(id);
        if (!user.hasOptAccess() || user.organizationId() == null
                || !user.organizationId().equalsIgnoreCase(request.getAssignedProviderOptId())) {
            throw new AccessDeniedException("Solo l'OPT o l'operatore destinatario può rispondere all'incarico.");
        }
        return request;
    }

    /**
     * Rifiuto richiesta (GRA-US10). Riservata al Banco.
     */
    public void reject(Long id, String reason) {
        CurrentUser currentUser = identityApi.getCurrentUser();
        if (!currentUser.isBanco()) {
            throw new AccessDeniedException("Operazione non consentita: solo l'incaricato del Banco può rifiutare la richiesta.");
        }

        ServiceRequest request = repository.findById(id)
                .orElseThrow(() -> new RequestNotFoundException("Richiesta non trovata: " + id));

        request.reject(reason);
        repository.save(request);
        notifyWorkflow(request,REJECTED,null);
    }

    /**
     * Annullamento richiesta.
     */
    public void cancel(Long id, String reason) {
        CurrentUser currentUser = identityApi.getCurrentUser();
        ServiceRequest request = getRequestById(id);

        if (currentUser.isOperatore()) {
            throw new AccessDeniedException("L'operatore non può annullare le richieste dell'organizzazione.");
        }

        if (currentUser.isOpt() && request.getStatus() != com.example.demo.requests.domain.RequestStatus.INVIATA) {
            throw new AccessDeniedException("L'OPT richiedente non può più annullare una richiesta già presa in carico dal Banco.");
        }

        request.cancel(reason);
        repository.save(request);
        notifyWorkflow(request,CANCELLED,null);
    }

    /**
     * Eliminazione fisica definitiva della richiesta dal database.
     * Riservata esclusivamente al Banco.
     */
    public void deleteRequest(Long id) {
        CurrentUser currentUser = identityApi.getCurrentUser();
        if (!currentUser.isBanco()) {
            throw new AccessDeniedException("Operazione non consentita: solo l'incaricato del Banco può eliminare le richieste.");
        }

        ServiceRequest request = repository.findById(id)
                .orElseThrow(() -> new RequestNotFoundException("Richiesta non trovata: " + id));

        repository.deleteById(request.getId());
    }

    @Override
    @Transactional(readOnly = true)
    public List<RequestSummaryDto> findVisibleRequests() {
        return getVisibleRequests().stream()
                .map(r -> new RequestSummaryDto(
                        r.getId(),
                        r.getCode(),
                        r.getOptId(),
                        r.getMeasureCode(),
                        r.getStatus(),
                        r.getStage()
                ))
                .toList();
    }
}
