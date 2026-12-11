package com.example.demo.requests.domain;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Embeddable
public class AssignmentEvent {
    private String providerOptId;
    private String action;
    @Column(length = 1000)
    private String notes;
    private LocalDateTime occurredAt;

    protected AssignmentEvent() {}
    public AssignmentEvent(String providerOptId, String action, String notes, LocalDateTime occurredAt) {
        this.providerOptId = providerOptId;
        this.action = action;
        this.notes = notes;
        this.occurredAt = occurredAt;
    }
    public String getProviderOptId() { return providerOptId; }
    public String getAction() { return action; }
    public String getNotes() { return notes; }
    public LocalDateTime getOccurredAt() { return occurredAt; }
}
