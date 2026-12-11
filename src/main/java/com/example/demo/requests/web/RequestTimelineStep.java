package com.example.demo.requests.web;

import com.example.demo.requests.domain.*;
import java.time.LocalDateTime;
import java.util.List;

/** Public progress only: no assignment recipients, responses or internal refusal reasons. */
public record RequestTimelineStep(String code, String label, String description, String state, LocalDateTime date) {
    public static List<RequestTimelineStep> forRequester(ServiceRequest request) {
        var stage=request.getStage();
        boolean sent=stage==RequestStage.INVIATA;
        boolean working=stage==RequestStage.IN_PROGRAMMAZIONE;
        boolean booked=stage==RequestStage.APPUNTAMENTO_CONFERMATO;
        boolean completed=stage==RequestStage.COMPLETATA;
        boolean closed=request.getStatus().isFinal();
        var appointment=request.getAppointment();
        boolean reviewed=working || booked || completed || !request.getAssignmentHistory().isEmpty();
        String workState=sent ? "upcoming" : working ? "current" : reviewed ? "done" : "skipped";
        String appointmentState=booked ? "current" : completed && appointment!=null ? "done" : closed ? "skipped" : "upcoming";
        String finalCode=closed ? stage.name() : RequestStage.COMPLETATA.name();
        String finalLabel=switch(stage) {
            case ANNULLATA -> "Richiesta annullata";
            case RIFIUTATA -> "Richiesta rifiutata";
            default -> "Completata";
        };
        String finalDescription=switch(stage) {
            case ANNULLATA -> "La pratica è stata annullata.";
            case RIFIUTATA -> "Il Banco ha chiuso la pratica senza erogazione.";
            case COMPLETATA -> "Il servizio è stato erogato e il Banco ha registrato l'esito.";
            default -> "Dopo l'erogazione, il Banco registra l'esito del servizio.";
        };
        return List.of(
            new RequestTimelineStep("INVIATA","Richiesta inviata","La richiesta è stata trasmessa al Banco.",sent ? "current" : "done",request.getCreatedAt()),
            new RequestTimelineStep("IN_PROGRAMMAZIONE","In lavorazione",reviewed ? "Il Banco coordina il servizio e l'organizzazione dell'appuntamento." : closed ? "Passaggio non registrato per questa pratica." : "Il Banco prenderà in carico la richiesta.",workState,null),
            new RequestTimelineStep("APPUNTAMENTO_CONFERMATO","Appuntamento confermato",appointment!=null ? "Data, ora e modalità sono disponibili nella scheda dell'appuntamento." : closed ? "Nessun appuntamento attivo registrato per questa pratica." : "Il Banco concorderà e confermerà data, ora e modalità.",appointmentState,appointment!=null ? appointment.getConfirmedAt() : null),
            new RequestTimelineStep(finalCode,finalLabel,finalDescription,closed ? "current" : "upcoming",closed ? request.getUpdatedAt() : null)
        );
    }
}
