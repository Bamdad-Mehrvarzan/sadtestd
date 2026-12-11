package com.example.demo.appointments.domain;

public enum AppointmentMode {
    ONLINE("Online"), IN_SEDE("In sede");
    private final String label;
    AppointmentMode(String label) { this.label = label; }
    public String getLabel() { return label; }
}
