package com.example.demo.requests.web;

import java.time.LocalDateTime;

public record AssignmentHistoryView(String providerCode, String providerName, String action,
                                    String notes, LocalDateTime occurredAt) {}
