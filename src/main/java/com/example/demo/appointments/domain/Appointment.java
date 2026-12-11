package com.example.demo.appointments.domain;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.UUID;

@Embeddable
public class Appointment {
    @Column(length=36) private String appointmentId;
    @Column(length=50) private String providerOptId;
    @Enumerated(EnumType.STRING) @Column(length=20) private AppointmentMode mode;
    private LocalDateTime scheduledAt;
    @Column(length=120) private String platform;
    @Column(length=1000) private String meetingUrl;
    @Column(length=500) private String address;
    @Column(length=1000) private String instructions;
    private LocalDateTime confirmedAt;
    private LocalDateTime cancelledAt;
    @Column(length=200) private String cancellationReason;

    protected Appointment() {}
    /** The Banco records time and mode; the provider agrees access details with the assisted person. */
    public Appointment(String providerOptId, AppointmentMode mode, LocalDateTime scheduledAt, String instructions) {
        this(providerOptId,mode,scheduledAt,null,null,null,instructions);
    }
    public Appointment(String providerOptId, AppointmentMode mode, LocalDateTime scheduledAt,
                       String platform, String meetingUrl, String address, String instructions) {
        if (providerOptId == null || providerOptId.isBlank()) throw new IllegalArgumentException("Erogatore mancante: ricarica il ticket.");
        if (mode == null) throw new IllegalArgumentException("Scegli la modalità Online oppure In sede.");
        if (scheduledAt == null || !scheduledAt.isAfter(now()))
            throw new IllegalArgumentException("Inserisci data e ora future per l'appuntamento (ora italiana).");
        this.providerOptId=providerOptId;
        this.mode=mode; this.scheduledAt=scheduledAt;
        if (mode == AppointmentMode.ONLINE) {
            this.platform=AppointmentSettings.text(platform,120,"La piattaforma");
            this.meetingUrl=AppointmentSettings.webLink(meetingUrl);
        } else {
            this.address=AppointmentSettings.text(address,500,"L'indirizzo");
        }
        this.instructions=AppointmentSettings.text(instructions,1000,"Le indicazioni");
        this.appointmentId=UUID.randomUUID().toString(); this.confirmedAt=now();
    }
    public static LocalDateTime now() { return LocalDateTime.now(ZoneId.of("Europe/Rome")); }
    public void cancel(String reason) {
        if (cancelledAt == null) { cancelledAt=now(); cancellationReason=reason; }
    }
    public boolean isConfirmed() { return cancelledAt == null; }
    public String getAppointmentId() { return appointmentId; }
    public String getProviderOptId() { return providerOptId; }
    public AppointmentMode getMode() { return mode; }
    public LocalDateTime getScheduledAt() { return scheduledAt; }
    public String getPlatform() { return platform; }
    public String getMeetingUrl() { return meetingUrl; }
    public String getAddress() { return address; }
    public String getInstructions() { return instructions; }
    public LocalDateTime getConfirmedAt() { return confirmedAt; }
    public LocalDateTime getCancelledAt() { return cancelledAt; }
    public String getCancellationReason() { return cancellationReason; }
}
