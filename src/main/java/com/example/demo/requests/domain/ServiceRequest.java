package com.example.demo.requests.domain;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "service_requests")
public class ServiceRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String code;

    /**
     * OPT Richiedente: l'organizzazione che ha inserito la richiesta anonima.
     */
    @Column(nullable = false)
    private String optId;

    @Column(nullable = false)
    private String measureCode;

    @Column(length = 1000)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private RequestStatus status;

    /**
     * OPT Erogatrice individuata e assegnata dal Banco (GRA-US3, GRA-US4).
     */
    private String assignedProviderOptId;

    @Enumerated(EnumType.STRING)
    @Column(length = 30, columnDefinition = "varchar(30)")
    private AssignmentStatus assignmentStatus;

    @Column(length = 1000)
    private String providerResponseNotes;

    @ElementCollection
    @CollectionTable(name = "request_assignment_events", joinColumns = @JoinColumn(name = "request_id"))
    @OrderColumn(name = "event_order")
    private List<AssignmentEvent> assignmentHistory = new ArrayList<>();

    @ElementCollection
    @CollectionTable(name="request_appointments", joinColumns=@JoinColumn(name="request_id"))
    @OrderColumn(name="appointment_order")
    private List<com.example.demo.appointments.domain.Appointment> appointments = new ArrayList<>();

    @ElementCollection
    @CollectionTable(name="request_appointment_changes",joinColumns=@JoinColumn(name="request_id"))
    @OrderColumn(name="change_order")
    private List<com.example.demo.appointments.domain.AppointmentChange> appointmentChanges=new ArrayList<>();
    public List<com.example.demo.appointments.domain.AppointmentChange> getAppointmentChanges(){return List.copyOf(appointmentChanges);}
    public com.example.demo.appointments.domain.AppointmentChange getPendingAppointmentChange(){return appointmentChanges.stream().filter(com.example.demo.appointments.domain.AppointmentChange::isPending).findFirst().orElse(null);}
    public void requestAppointmentChange(String org,String username,String reason,String alternatives){
        if(!isAppointmentEditable() || getAppointment()==null) throw new InvalidStateTransitionException("La pratica deve essere aperta e l’appuntamento confermato.");
        if(getPendingAppointmentChange()!=null) throw new InvalidStateTransitionException("Una richiesta di modifica è già in attesa di risposta.");
        if(reason==null || reason.isBlank()) throw new IllegalArgumentException("Indica il motivo della modifica.");
        validateNotesLength(reason);validateNotesLength(alternatives);
        appointmentChanges.add(new com.example.demo.appointments.domain.AppointmentChange(getAppointment().getAppointmentId(),org,username,reason.strip(),alternatives==null?null:alternatives.strip()));
        recordAssignment("Modifica appuntamento richiesta da "+org,reason.strip());updatedAt=LocalDateTime.now();
    }
    public void declineAppointmentChange(String reason){
        if(!isAppointmentEditable() || getPendingAppointmentChange()==null) throw new InvalidStateTransitionException("Non ci sono richieste di modifica da gestire.");
        if(reason==null || reason.isBlank()) throw new IllegalArgumentException("Indica perché la modifica non viene accolta.");
        validateNotesLength(reason);getPendingAppointmentChange().resolve("DECLINED",reason.strip());
        recordAssignment("Modifica non accolta dal Banco",reason.strip());updatedAt=LocalDateTime.now();
    }
    @Embedded private AssistedContact assistedContact;
    public String getAssistedPhone(){return assistedContact==null?null:assistedContact.getPhone();}
    public String getAssistedEmail(){return assistedContact==null?null:assistedContact.getEmail();}
    public void setAssistedContact(AssistedContact contact){
        if(status!=RequestStatus.INVIATA) throw new InvalidStateTransitionException("I recapiti si indicano all’invio della richiesta.");
        assistedContact=contact;
    }
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /**
     * Esito o motivazione finale comunicata dal Banco all'OPT richiedente (GRA-US10).
     */
    @Column(length = 1000)
    private String outcomeNotes;

    /**
     * Tipologia del beneficiario: "SINGOLO" (Persona singola) o "NUCLEO_FAMILIARE" (Famiglia).
     */
    @Column(length = 30)
    private String beneficiaryType = "SINGOLO";

    /**
     * Numero di componenti: 1 se singolo, >= 2 se nucleo familiare.
     */
    @Column(nullable = false)
    private Integer peopleCount = 1;

    /**
     * Comune di origine o residenza della persona o famiglia destinataria.
     */
    @Column(length = 100)
    private String originMunicipality;

    @Embedded
    @AttributeOverrides({
        @AttributeOverride(name="daysCsv",column=@Column(name="requester_appointment_days",length=100)),
        @AttributeOverride(name="timeBandsCsv",column=@Column(name="requester_appointment_bands",length=50)),
        @AttributeOverride(name="modesCsv",column=@Column(name="requester_appointment_modes",length=30))
    })
    private com.example.demo.appointments.domain.AppointmentAvailability requesterAppointmentPreferences;

    @Embedded
    @AttributeOverrides({
        @AttributeOverride(name="daysCsv",column=@Column(name="provider_appointment_days",length=100)),
        @AttributeOverride(name="timeBandsCsv",column=@Column(name="provider_appointment_bands",length=50)),
        @AttributeOverride(name="modesCsv",column=@Column(name="provider_appointment_modes",length=30))
    })
    private com.example.demo.appointments.domain.AppointmentAvailability providerAppointmentAvailability;

    public com.example.demo.appointments.domain.AppointmentAvailability getRequesterAppointmentPreferences() {
        return requesterAppointmentPreferences == null ? com.example.demo.appointments.domain.AppointmentAvailability.empty() : requesterAppointmentPreferences;
    }
    public com.example.demo.appointments.domain.AppointmentAvailability getProviderAppointmentAvailability() {
        return providerAppointmentAvailability == null ? com.example.demo.appointments.domain.AppointmentAvailability.empty() : providerAppointmentAvailability;
    }
    public void setRequesterAppointmentPreferences(com.example.demo.appointments.domain.AppointmentAvailability preferences) {
        if(status != RequestStatus.INVIATA) throw new InvalidStateTransitionException("Le preferenze si indicano all'invio della richiesta.");
        requesterAppointmentPreferences=preferences;
    }
    public com.example.demo.appointments.domain.AppointmentAvailability getCommonAppointmentAvailability() {
        return getRequesterAppointmentPreferences().commonWith(getProviderAppointmentAvailability());
    }
    public boolean isAppointmentAvailabilityConflict() {
        return getRequesterAppointmentPreferences().conflictsWith(getProviderAppointmentAvailability());
    }

    protected ServiceRequest() {
        // Required by JPA
    }

    public ServiceRequest(String code, String optId, String measureCode, String description) {
        this(code, optId, measureCode, description, "SINGOLO", 1, null);
    }

    public ServiceRequest(String code, String optId, String measureCode, String description,
                          String beneficiaryType, Integer peopleCount, String originMunicipality) {
        if (code == null || code.isBlank()) {
            throw new IllegalArgumentException("Il codice della richiesta non può essere vuoto");
        }
        if (optId == null || optId.isBlank()) {
            throw new IllegalArgumentException("L'OPT richiedente non può essere vuota");
        }
        if (measureCode == null || measureCode.isBlank()) {
            throw new IllegalArgumentException("Il codice misura non può essere vuoto");
        }
        validateNotesLength(description);

        this.code = code;
        this.optId = optId;
        this.measureCode = measureCode;
        this.description = description;
        this.status = RequestStatus.INVIATA;
        this.beneficiaryType = ("NUCLEO_FAMILIARE".equalsIgnoreCase(beneficiaryType)) ? "NUCLEO_FAMILIARE" : "SINGOLO";
        this.peopleCount = "NUCLEO_FAMILIARE".equals(this.beneficiaryType)
                ? (peopleCount != null && peopleCount >= 2 ? peopleCount : 2)
                : 1;
        this.originMunicipality = (originMunicipality != null && !originMunicipality.isBlank()) ? originMunicipality.trim() : null;
        this.createdAt = LocalDateTime.now();
        this.updatedAt = LocalDateTime.now();
    }

    // --- Metodi di transizione di stato incapsulati nel dominio (ADR 6 - QS-06) ---

    /**
     * Presa in carico da parte del Banco (GRA-US2).
     */
    public void startReview() {
        if (this.status != RequestStatus.INVIATA) {
            throw new InvalidStateTransitionException(
                    "Transizione non consentita: impossibile prendere in carico una richiesta in stato '" + this.status.getLabel() + "'."
            );
        }
        this.status = RequestStatus.IN_PROGRAMMAZIONE;
        this.updatedAt = LocalDateTime.now();
    }

    /**
     * Assegnazione dell'OPT erogatrice idonea da parte del Banco (GRA-US4).
     */
    public void assignProvider(String providerOptId) {
        assignProvider(providerOptId, null);
    }

    public void assignProvider(String providerOptId, String changeReason) {
        if (this.status != RequestStatus.IN_PROGRAMMAZIONE) {
            throw new InvalidStateTransitionException(
                    "Assegnazione non consentita: la richiesta deve essere in programmazione per assegnare un'OPT erogatrice."
            );
        }
        requireAssignmentEditable();
        if (providerOptId == null || providerOptId.isBlank()) {
            throw new IllegalArgumentException("L'identificativo dell'OPT erogatrice non può essere vuoto.");
        }
        if (providerOptId.equalsIgnoreCase(assignedProviderOptId)
                && getAssignmentStatus() != AssignmentStatus.RIFIUTATO) {
            throw new InvalidStateTransitionException("L'incarico è già assegnato a questo erogatore.");
        }
        boolean replacingActiveAssignment = assignedProviderOptId != null
                && getAssignmentStatus() != AssignmentStatus.RIFIUTATO;
        if (replacingActiveAssignment) {
            if (changeReason == null || changeReason.isBlank()) {
                throw new IllegalArgumentException("Inserisci il motivo del cambio di erogatore.");
            }
            validateNotesLength(changeReason);
        }
        preserveExistingAssignment();
        if (replacingActiveAssignment) {
            recordAssignment("Sostituito dal Banco", changeReason.strip());
        }
        this.assignedProviderOptId = providerOptId;
        cancelAppointments("Incarico riassegnato a un altro erogatore");
        this.assignmentStatus = AssignmentStatus.IN_ATTESA;
        this.providerAppointmentAvailability = null;
        this.providerResponseNotes = null;
        recordAssignment("Assegnato dal Banco", null);
        this.updatedAt = LocalDateTime.now();
    }

    public void acceptAssignment() {
        acceptAssignment(com.example.demo.appointments.domain.AppointmentAvailability.empty());
    }

    public void acceptAssignment(com.example.demo.appointments.domain.AppointmentAvailability availability) {
        requirePendingAssignment();
        preserveExistingAssignment();
        providerAppointmentAvailability = availability;
        assignmentStatus = AssignmentStatus.ACCETTATO;
        recordAssignment("Accettato dall'erogatore", availability == null || availability.isUnspecified() ? null : availability.getSummary());
        updatedAt = LocalDateTime.now();
    }

    public void declineAssignment(String reason) {
        requirePendingAssignment();
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("Indica il motivo del rifiuto dell'incarico.");
        }
        validateNotesLength(reason);
        preserveExistingAssignment();
        assignmentStatus = AssignmentStatus.RIFIUTATO;
        providerResponseNotes = reason.trim();
        recordAssignment("Rifiutato dall'erogatore", providerResponseNotes);
        updatedAt = LocalDateTime.now();
    }

    private void requirePendingAssignment() {
        if (status != RequestStatus.IN_PROGRAMMAZIONE || assignedProviderOptId == null
                || getAssignmentStatus() != AssignmentStatus.IN_ATTESA) {
            throw new InvalidStateTransitionException("L'incarico non è in attesa di risposta.");
        }
    }

    public boolean isAssignmentEditable() {
        return status == RequestStatus.IN_PROGRAMMAZIONE && getAppointment() == null;
    }

    private void requireAssignmentEditable() {
        if (!isAssignmentEditable()) throw new InvalidStateTransitionException(
                "L'incarico non è modificabile dopo la conferma dell'appuntamento o la chiusura della pratica.");
    }

    public void revokeAssignment(String reason) {
        requireAssignmentEditable();
        if (status != RequestStatus.IN_PROGRAMMAZIONE || assignedProviderOptId == null
                || getAssignmentStatus() == AssignmentStatus.RIFIUTATO) {
            throw new InvalidStateTransitionException("Non c'è un incarico attivo da revocare.");
        }
        if (reason == null || reason.isBlank()) throw new IllegalArgumentException("Indica il motivo della revoca.");
        validateNotesLength(reason);
        preserveExistingAssignment();
        recordAssignment("Revocato dal Banco", reason.trim());
        cancelAppointments("Incarico revocato dal Banco");
        assignedProviderOptId = null;
        assignmentStatus = AssignmentStatus.NON_ASSEGNATO;
        providerAppointmentAvailability = null;
        providerResponseNotes = null;
        updatedAt = LocalDateTime.now();
    }

    private void preserveExistingAssignment() {
        if (assignmentHistory.isEmpty() && assignedProviderOptId != null) {
            assignmentHistory.add(new AssignmentEvent(assignedProviderOptId,
                    "Stato precedente: " + getAssignmentStatus().getLabel(), providerResponseNotes, updatedAt));
        }
    }

    private void recordAssignment(String action, String notes) {
        assignmentHistory.add(new AssignmentEvent(assignedProviderOptId, action, notes, LocalDateTime.now()));
    }

    public List<AssignmentEvent> getAssignmentHistory() { return List.copyOf(assignmentHistory); }

    public AssignmentStatus getAssignmentStatus() {
        if (assignmentStatus != null) return assignmentStatus;
        if (assignedProviderOptId == null) return AssignmentStatus.NON_ASSEGNATO;
        // Compatibilità con i record preesistenti: non riaprire quelli già conclusi.
        return status == RequestStatus.COMPLETATA ? AssignmentStatus.ACCETTATO : AssignmentStatus.IN_ATTESA;
    }

    public String getProviderResponseNotes() { return providerResponseNotes; }

    public List<com.example.demo.appointments.domain.Appointment> getAppointments() { return List.copyOf(appointments); }

    public com.example.demo.appointments.domain.Appointment getAppointment() {
        return appointments.stream().filter(a -> a.isConfirmed() && a.getProviderOptId().equalsIgnoreCase(assignedProviderOptId))
                .reduce((previous, latest) -> latest).orElse(null);
    }

    public boolean isAppointmentEditable() {
        return status == RequestStatus.IN_PROGRAMMAZIONE && getAssignmentStatus() == AssignmentStatus.ACCETTATO
                && assignedProviderOptId != null;
    }

    public boolean isReadyToComplete() { return isAppointmentEditable() && getAppointment() != null && getPendingAppointmentChange()==null; }

    public void confirmAppointment(com.example.demo.appointments.domain.Appointment appointment) {
        if (!isAppointmentEditable()) throw new InvalidStateTransitionException("Appuntamento non modificabile: la pratica deve essere aperta e l’incarico accettato.");
        if (appointment == null || !appointment.isConfirmed() || !assignedProviderOptId.equalsIgnoreCase(appointment.getProviderOptId()))
            throw new IllegalArgumentException("L'erogatore è cambiato: ricarica il ticket prima di confermare l'appuntamento.");
        if (!appointment.getScheduledAt().isAfter(com.example.demo.appointments.domain.Appointment.now()))
            throw new IllegalArgumentException("Inserisci data e ora future per l'appuntamento.");
        boolean updating = getAppointment() != null;
        if(getPendingAppointmentChange()!=null) getPendingAppointmentChange().resolve("RESCHEDULED","Nuovo appuntamento confermato dal Banco");
        cancelAppointments("Appuntamento sostituito da una nuova conferma");
        appointments.add(appointment);
        recordAssignment(updating ? "Appuntamento aggiornato dal Banco" : "Appuntamento confermato dal Banco",
                appointment.getMode().getLabel() + " — " + appointment.getScheduledAt().format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")));
        updatedAt = LocalDateTime.now();
    }

    private void cancelAppointments(String reason) {
        if(getPendingAppointmentChange()!=null) getPendingAppointmentChange().resolve("CLOSED",reason);
        appointments.stream().filter(com.example.demo.appointments.domain.Appointment::isConfirmed).forEach(a -> a.cancel(reason));
    }

    public String getProgressLabel() {
        if (getStage() == RequestStage.APPUNTAMENTO_CONFERMATO) return getStage().getLabel();
        return status == RequestStatus.IN_PROGRAMMAZIONE
                ? getAssignmentStatus().getLabel() : status.getLabel();
    }

    /**
     * Etichetta di stato visibile dall'OPT richiedente che ha sottomesso la richiesta.
     * Gli stati interni di incarico e accettazione dell'erogatore non vengono mostrati
     * alla richiedente, che visualizza "In lavorazione" fino alla conferma dell'appuntamento.
     */
    public String getRequesterProgressLabel() {
        if (getStage() == RequestStage.APPUNTAMENTO_CONFERMATO) return getStage().getLabel();
        return status == RequestStatus.IN_PROGRAMMAZIONE ? "In lavorazione" : status.getLabel();
    }

    public RequestStage getStage() {
        return status == RequestStatus.IN_PROGRAMMAZIONE && getAssignmentStatus() == AssignmentStatus.ACCETTATO && getAppointment() != null
                ? RequestStage.APPUNTAMENTO_CONFERMATO : RequestStage.valueOf(status.name());
    }

    public String getProgressBadgeClass() {
        return status == RequestStatus.IN_PROGRAMMAZIONE && getAssignmentStatus() == AssignmentStatus.RIFIUTATO
                ? "badge-status-rifiutata" : getStage().getBadgeClass();
    }

    public String getRequesterProgressBadgeClass() { return getStage().getBadgeClass(); }

    public String getNextStepLabel() {
        if (status.isFinal()) return "La pratica è conclusa.";
        if(getPendingAppointmentChange()!=null) return "Modifica appuntamento richiesta: riprogramma oppure comunica perché non può essere accolta.";
        if (status == RequestStatus.INVIATA) return "Prendi in carico la richiesta per iniziare.";
        if (getStage() == RequestStage.APPUNTAMENTO_CONFERMATO)
            return "Appuntamento confermato. Puoi modificarlo fino alla chiusura della pratica; l’incarico è bloccato.";
        return switch (getAssignmentStatus()) {
            case IN_ATTESA -> "Attendi la risposta dell'erogatore.";
            case ACCETTATO -> "Inserisci e conferma l'appuntamento per proseguire.";
            case RIFIUTATO -> "L'incarico è stato rifiutato: scegli un nuovo erogatore.";
            default -> "Scegli un erogatore per proseguire.";
        };
    }

    /**
     * Completamento della richiesta e comunicazione esito (GRA-US10).
     */
    public void complete(String finalNotes) {
        if (this.status != RequestStatus.IN_PROGRAMMAZIONE) {
            throw new InvalidStateTransitionException(
                    "Transizione non consentita: impossibile completare una richiesta in stato '" + this.status.getLabel() + "'. La richiesta deve essere prima in programmazione."
            );
        }
        validateNotesLength(finalNotes);
        if (getAssignmentStatus() != AssignmentStatus.ACCETTATO) {
            throw new InvalidStateTransitionException("L'erogatore deve accettare l'incarico prima del completamento.");
        }
        if (getAppointment() == null) throw new InvalidStateTransitionException("Conferma un appuntamento prima di completare il ticket.");
        if(getPendingAppointmentChange()!=null) throw new InvalidStateTransitionException("Gestisci la richiesta di modifica prima di chiudere la pratica.");
        recordAssignment("Pratica chiusa dal Banco", finalNotes);
        this.status = RequestStatus.COMPLETATA;
        this.outcomeNotes = finalNotes;
        this.updatedAt = LocalDateTime.now();
    }

    /**
     * Annullamento richiesta.
     */
    public void cancel(String reason) {
        if (this.status.isFinal()) {
            throw new InvalidStateTransitionException(
                    "Transizione non consentita: impossibile annullare una richiesta già conclusa in stato '" + this.status.getLabel() + "'."
            );
        }
        validateNotesLength(reason);
        this.status = RequestStatus.ANNULLATA;
        cancelAppointments("Richiesta annullata");
        this.outcomeNotes = reason;
        this.updatedAt = LocalDateTime.now();
    }

    /**
     * Rifiuto richiesta da parte del Banco (GRA-US10).
     */
    public void reject(String reason) {
        if (this.status.isFinal()) {
            throw new InvalidStateTransitionException(
                    "Transizione non consentita: impossibile rifiutare una richiesta già conclusa in stato '" + this.status.getLabel() + "'."
            );
        }
        validateNotesLength(reason);
        this.status = RequestStatus.RIFIUTATA;
        cancelAppointments("Richiesta chiusa senza erogazione");
        this.outcomeNotes = reason;
        this.updatedAt = LocalDateTime.now();
    }

    private static void validateNotesLength(String notes) {
        if (notes != null && notes.length() > 1000) {
            throw new IllegalArgumentException("La descrizione e le note possono contenere al massimo 1000 caratteri.");
        }
    }

    // --- Getters ---

    public Long getId() {
        return id;
    }

    public String getCode() {
        return code;
    }

    /** Riferimento breve per l'interfaccia, derivato dalla chiave univoca del database. */
    public String getDisplayCode() {
        return id == null ? code : "REQ-%04d".formatted(id);
    }

    public String getOptId() {
        return optId;
    }

    public String getMeasureCode() {
        return measureCode;
    }

    public String getDescription() {
        return description;
    }

    public RequestStatus getStatus() {
        return status;
    }

    public String getAssignedProviderOptId() {
        return assignedProviderOptId;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public String getOutcomeNotes() {
        return outcomeNotes;
    }

    public String getBeneficiaryType() {
        return beneficiaryType != null ? beneficiaryType : "SINGOLO";
    }

    public boolean isNucleoFamiliare() {
        return "NUCLEO_FAMILIARE".equalsIgnoreCase(getBeneficiaryType());
    }

    public Integer getPeopleCount() {
        return (peopleCount != null && peopleCount > 0) ? peopleCount : 1;
    }

    public String getOriginMunicipality() {
        return originMunicipality;
    }

    public String getBeneficiaryBadge() {
        if (isNucleoFamiliare()) {
            return "Nucleo familiare (" + getPeopleCount() + ")";
        }
        return "Singola persona";
    }

    public String getBeneficiarySummary() {
        String mun = (originMunicipality != null && !originMunicipality.isBlank()) ? " · " + originMunicipality.trim() : "";
        if (isNucleoFamiliare()) {
            int count = getPeopleCount();
            return "Nucleo familiare (" + count + " person" + (count == 1 ? "a" : "e") + ")" + mun;
        }
        return "Singola persona" + mun;
    }
}
