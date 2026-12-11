package com.example.demo.appointments.web;

import com.example.demo.appointments.domain.*;
import java.time.LocalDateTime;

public class AppointmentForm {
    private String providerOptId;
    private String mode;
    private String scheduledAt;
    private String instructions;
    public Appointment toAppointment() {
        AppointmentMode parsedMode;
        LocalDateTime parsedTime;
        try { parsedMode=AppointmentMode.valueOf(mode == null ? "" : mode); }
        catch (IllegalArgumentException e) { throw new IllegalArgumentException("Scegli Online oppure In sede."); }
        try { parsedTime=LocalDateTime.parse(scheduledAt == null ? "" : scheduledAt); }
        catch (java.time.format.DateTimeParseException e) { throw new IllegalArgumentException("Inserisci una data e un'ora valide."); }
        return new Appointment(providerOptId,parsedMode,parsedTime,instructions);
    }
    public String getProviderOptId() { return providerOptId; }
    public void setProviderOptId(String value) { providerOptId=value; }
    public String getMode() { return mode; }
    public void setMode(String value) { mode=value; }
    public String getScheduledAt() { return scheduledAt; }
    public void setScheduledAt(String value) { scheduledAt=value; }
    public String getInstructions() { return instructions; }
    public void setInstructions(String value) { instructions=value; }
}
