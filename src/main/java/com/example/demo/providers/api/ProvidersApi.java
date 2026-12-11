package com.example.demo.providers.api;

import java.util.List;
import java.util.Optional;

public interface ProvidersApi {
    List<ProviderDto> findAllProviders();
    List<ProviderDto> findByMeasure(String measureCode);
    Optional<ProviderDto> findById(String id);

    default java.util.Map<String, com.example.demo.appointments.domain.AppointmentSettings> getAppointmentSettings(String optId) {
        return java.util.Map.of();
    }

    default void updateAppointmentSettings(String optId, String measureCode, com.example.demo.appointments.domain.AppointmentSettings settings) {
        throw new UnsupportedOperationException();
    }

    default void updateOptMeasures(String optId, List<String> measures) {
        throw new UnsupportedOperationException();
    }
}
