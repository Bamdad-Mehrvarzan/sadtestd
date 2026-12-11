package com.example.demo.providers.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.util.Arrays;
import java.util.List;

@Entity
@Table(name = "providers")
public class ProviderEntity {

    @Id
    @Column(length = 50)
    private String id;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false, length = 50)
    private String optId;

    @Column(length = 500)
    private String supportedMeasuresCsv;

    @jakarta.persistence.ElementCollection
    @jakarta.persistence.CollectionTable(name="provider_appointment_settings", joinColumns=@jakarta.persistence.JoinColumn(name="provider_id"))
    @jakarta.persistence.MapKeyColumn(name="measure_code", length=50)
    private java.util.Map<String, com.example.demo.appointments.domain.AppointmentSettings> appointmentSettings = new java.util.HashMap<>();

    public java.util.Map<String, com.example.demo.appointments.domain.AppointmentSettings> getAppointmentSettings() {
        return java.util.Map.copyOf(appointmentSettings);
    }

    public void updateAppointmentSettings(String measureCode, com.example.demo.appointments.domain.AppointmentSettings settings) {
        if (!getSupportedMeasures().contains(measureCode)) throw new IllegalArgumentException("Associa prima questa misura all'erogatore.");
        if (settings == null) throw new IllegalArgumentException("Indica le modalità di appuntamento.");
        appointmentSettings.put(measureCode, settings);
    }

    protected ProviderEntity() {
    }

    public ProviderEntity(String id, String name, String optId, List<String> supportedMeasures) {
        this.id = id;
        this.name = name;
        this.optId = optId;
        this.supportedMeasuresCsv = (supportedMeasures != null) ? String.join(",", supportedMeasures) : "";
    }

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getOptId() {
        return optId;
    }

    public List<String> getSupportedMeasures() {
        if (supportedMeasuresCsv == null || supportedMeasuresCsv.isBlank()) {
            return List.of();
        }
        return Arrays.stream(supportedMeasuresCsv.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
    }

    public void updateSupportedMeasures(List<String> supportedMeasures) {
        this.supportedMeasuresCsv = (supportedMeasures != null) ? String.join(",", supportedMeasures) : "";
        appointmentSettings.keySet().retainAll(getSupportedMeasures());
    }
}
