package com.example.demo.appointments.domain;

public enum AppointmentTimeBand {
    MATTINA("Mattina"), POMERIGGIO("Pomeriggio"), SERA("Sera");
    private final String label;
    AppointmentTimeBand(String label) { this.label=label; }
    public String getLabel() { return label; }
}
