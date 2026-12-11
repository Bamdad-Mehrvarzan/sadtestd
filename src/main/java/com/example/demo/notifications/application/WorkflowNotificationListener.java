package com.example.demo.notifications.application;

import com.example.demo.common.events.RequestWorkflowEvent;
import com.example.demo.notifications.domain.AppNotification;
import com.example.demo.notifications.infrastructure.NotificationRepository;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import java.time.format.DateTimeFormatter;
import java.util.*;

/** In-app delivery joins the workflow transaction. Future email delivery can consume the same event after commit. */
@Component
public class WorkflowNotificationListener {
    private final NotificationRepository notifications;
    public WorkflowNotificationListener(NotificationRepository notifications){this.notifications=notifications;}
    @EventListener @Transactional
    public void onWorkflow(RequestWorkflowEvent event){
        var recipients=new LinkedHashSet<String>();String title;String body;String panel="summary";
        switch(event.kind()){
            case REQUEST_CREATED->{recipients.add(NotificationService.BANCO);title="Nuova richiesta ricevuta";body="È arrivata una nuova richiesta di servizio da prendere in carico.";}
            case REQUEST_STARTED->{addOrganization(recipients,event.requesterOptId());title="Richiesta presa in carico";body="Il Banco ha iniziato la gestione della tua richiesta.";}
            case ASSIGNED->{
                addOrganization(recipients,event.providerOptId());title="Nuovo incarico da accettare";body="Il Banco ha assegnato questa richiesta alla tua organizzazione. Consulta il ticket per rispondere.";panel="assignment";
                if(event.previousProviderOptId()!=null && !event.previousProviderOptId().equalsIgnoreCase(event.providerOptId()))
                    save(NotificationService.organization(event.previousProviderOptId()),"Incarico riassegnato","Il Banco ha assegnato l’incarico a un altro erogatore.","assignment",event);
            }
            case ACCEPTED->{recipients.add(NotificationService.BANCO);title="Incarico accettato";body="L’erogatore ha accettato. Puoi concordare l’appuntamento.";panel="appointment";}
            case DECLINED->{recipients.add(NotificationService.BANCO);title="Incarico rifiutato";body="L’erogatore ha rifiutato l’incarico. Scegli un nuovo destinatario.";panel="assignment";}
            case REVOKED->{addOrganization(recipients,event.previousProviderOptId());title="Incarico revocato";body="Il Banco ha revocato l’incarico relativo a questa richiesta.";panel="assignment";}
            case APPOINTMENT_CHANGE_REQUESTED->{recipients.add(NotificationService.BANCO);title="Richiesta di modifica appuntamento";body="Il destinatario "+event.previousProviderOptId()+" ha richiesto una modifica. Consulta motivo e disponibilità nel ticket. L’appuntamento attuale resta confermato.";panel="appointment";}
            case APPOINTMENT_CHANGE_DECLINED->{addOrganization(recipients,event.requesterOptId());addOrganization(recipients,event.providerOptId());title="Modifica appuntamento non accolta";body="Il Banco non ha accolto la modifica. Consulta la motivazione nel ticket. L’appuntamento attuale resta confermato.";panel="appointment";}
            case APPOINTMENT_CONFIRMED,APPOINTMENT_UPDATED->{
                addOrganization(recipients,event.requesterOptId());addOrganization(recipients,event.providerOptId());
                title=event.kind()==RequestWorkflowEvent.Kind.APPOINTMENT_UPDATED?"Appuntamento aggiornato":"Appuntamento confermato";
                body="Appuntamento del "+event.appointmentTime().format(DateTimeFormatter.ofPattern("dd/MM/yyyy 'alle' HH:mm"))+" · "+event.appointmentMode()+". Consulta il ticket per i dettagli.";panel="appointment";
            }
            case COMPLETED->{addOrganization(recipients,event.requesterOptId());addOrganization(recipients,event.providerOptId());title="Pratica chiusa";body="Il Banco ha concluso la pratica. Dettagli e storico restano consultabili.";panel="history";}
            case REJECTED->{addOrganization(recipients,event.requesterOptId());addOrganization(recipients,event.providerOptId());title="Richiesta chiusa senza erogazione";body="Il Banco ha concluso la richiesta senza erogazione del servizio.";panel="history";}
            case CANCELLED->{recipients.add(NotificationService.BANCO);addOrganization(recipients,event.providerOptId());title="Richiesta annullata";body="La richiesta è stata annullata.";panel="history";}
            default->throw new IllegalArgumentException("Evento non gestito.");
        }
        for(var recipient:recipients)save(recipient,title,body,panel,event);
    }
    private void addOrganization(Set<String> recipients,String organization){if(organization!=null&&!organization.isBlank())recipients.add(NotificationService.organization(organization));}
    private void save(String recipient,String title,String body,String panel,RequestWorkflowEvent event){
        notifications.save(new AppNotification(recipient,title,body,new AppNotification.RequestWorkflowEventData(event.requestId(),event.requestCode(),panel,event.kind())));
    }
}
