package com.example.demo.common.events;

import java.time.LocalDateTime;

/** Immutable workflow snapshot, reusable by future delivery channels. */
public record RequestWorkflowEvent(Kind kind, Long requestId, String requestCode,
        String requesterOptId, String providerOptId, String previousProviderOptId,
        LocalDateTime appointmentTime, String appointmentMode) {
    public enum Kind {
        REQUEST_CREATED, REQUEST_STARTED, ASSIGNED, ACCEPTED, DECLINED, REVOKED,
        APPOINTMENT_CHANGE_REQUESTED, APPOINTMENT_CHANGE_DECLINED, APPOINTMENT_CONFIRMED, APPOINTMENT_UPDATED, COMPLETED, REJECTED, CANCELLED
    }
}
