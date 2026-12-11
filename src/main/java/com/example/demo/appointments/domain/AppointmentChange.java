package com.example.demo.appointments.domain;
import jakarta.persistence.*;
import java.time.LocalDateTime;
@Embeddable
public class AppointmentChange {
 private String appointmentId,requesterOrganization,requesterUsername,outcome;
 @Column(length=1000) private String reason;
 @Column(length=1000) private String alternatives;
 @Column(length=1000) private String resolution;
 private LocalDateTime requestedAt,resolvedAt;
 protected AppointmentChange(){}
 public AppointmentChange(String id,String org,String username,String reason,String alternatives){this.appointmentId=id;this.requesterOrganization=org;this.requesterUsername=username;this.reason=reason;this.alternatives=alternatives;requestedAt=Appointment.now();outcome="PENDING";}
 public boolean isPending(){return "PENDING".equals(outcome);}
 public void resolve(String outcome,String resolution){if(isPending()){this.outcome=outcome;this.resolution=resolution;resolvedAt=Appointment.now();}}
 public String getAppointmentId(){return appointmentId;}
 public String getRequesterOrganization(){return requesterOrganization;}
 public String getRequesterUsername(){return requesterUsername;}
 public String getReason(){return reason;}
 public String getAlternatives(){return alternatives;}
 public String getResolution(){return resolution;}
 public String getOutcome(){return outcome;}
 public LocalDateTime getRequestedAt(){return requestedAt;}
 public LocalDateTime getResolvedAt(){return resolvedAt;}
 public String getOutcomeLabel(){return switch(outcome){case "PENDING"->"Modifica richiesta";case "RESCHEDULED"->"Appuntamento riprogrammato";case "DECLINED"->"Modifica non accolta";default->"Pratica conclusa";};}
}
