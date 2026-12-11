package com.example.demo.appointments.application;

import com.example.demo.appointments.domain.*;
import com.example.demo.identity.api.IdentityApi;
import com.example.demo.requests.domain.ServiceRequestRepository;
import com.example.demo.requests.application.RequestNotFoundException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import com.example.demo.common.events.RequestWorkflowEvent;

@Service
@Transactional
public class AppointmentService {
    private final ServiceRequestRepository requests;
    private final IdentityApi identity;
    @jakarta.persistence.PersistenceContext private jakarta.persistence.EntityManager entityManager;
    private com.example.demo.requests.domain.ServiceRequest lockedRequest(Long id){
        var request=entityManager==null?requests.findById(id).orElse(null):entityManager.find(com.example.demo.requests.domain.ServiceRequest.class,id,jakarta.persistence.LockModeType.PESSIMISTIC_WRITE);
        if(request==null) throw new RequestNotFoundException("Richiesta non trovata.");return request;
    }
    public void requestChange(Long id,String reason,String alternatives){
        var actor=identity.getCurrentUser();var request=lockedRequest(id);
        if(!actor.hasOptAccess() || actor.organizationId()==null || !(actor.organizationId().equalsIgnoreCase(request.getOptId()) || actor.organizationId().equalsIgnoreCase(request.getAssignedProviderOptId()))) throw new AccessDeniedException("Solo i destinatari dell’appuntamento possono richiederne la modifica.");
        request.requestAppointmentChange(actor.organizationId(),actor.username(),reason,alternatives);requests.save(request);
        publishChange(request,RequestWorkflowEvent.Kind.APPOINTMENT_CHANGE_REQUESTED,actor.organizationId());
    }
    public void declineChange(Long id,String reason){
        if(!identity.getCurrentUser().isBanco()) throw new AccessDeniedException("Solo il Banco può gestire le richieste di modifica.");
        var request=lockedRequest(id);request.declineAppointmentChange(reason);requests.save(request);publishChange(request,RequestWorkflowEvent.Kind.APPOINTMENT_CHANGE_DECLINED,null);
    }
    private void publishChange(com.example.demo.requests.domain.ServiceRequest request,RequestWorkflowEvent.Kind kind,String org){
        if(workflowEvents!=null) workflowEvents.publishEvent(new RequestWorkflowEvent(kind,request.getId(),request.getDisplayCode(),request.getOptId(),request.getAssignedProviderOptId(),org,null,null));
    }
    private ApplicationEventPublisher workflowEvents;
    @Autowired public void setWorkflowEvents(ApplicationEventPublisher publisher){this.workflowEvents=publisher;}

    public AppointmentService(ServiceRequestRepository requests, IdentityApi identity) {
        this.requests=requests; this.identity=identity;
    }
    public void confirm(Long id, Appointment appointment) {
        if (!identity.getCurrentUser().isBanco()) throw new AccessDeniedException("Solo il Banco può confermare gli appuntamenti.");
        var request=lockedRequest(id);
        if (appointment == null) throw new IllegalArgumentException("Inserisci i dati dell'appuntamento.");
        var modes=request.getProviderAppointmentAvailability().getModes();
        if(!modes.isEmpty() && !modes.contains(appointment.getMode()))
            throw new IllegalArgumentException("La modalità scelta non rientra nelle disponibilità dichiarate dall'erogatore per questo incarico.");
        boolean updating=request.getAppointment()!=null;
        request.confirmAppointment(appointment);
        requests.save(request);
        if(workflowEvents!=null)workflowEvents.publishEvent(new RequestWorkflowEvent(
                updating?RequestWorkflowEvent.Kind.APPOINTMENT_UPDATED:RequestWorkflowEvent.Kind.APPOINTMENT_CONFIRMED,
                request.getId(),request.getDisplayCode(),request.getOptId(),request.getAssignedProviderOptId(),null,
                appointment.getScheduledAt(),appointment.getMode().getLabel()));
    }
}
