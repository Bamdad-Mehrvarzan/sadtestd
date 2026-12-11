package com.example.demo.providers.application;

import com.example.demo.providers.api.ProviderDto;
import com.example.demo.providers.api.ProvidersApi;
import com.example.demo.providers.domain.ProviderEntity;
import com.example.demo.providers.infrastructure.ProviderRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
@Transactional
public class ProvidersServiceImpl implements ProvidersApi {

    private final ProviderRepository repository;

    public ProvidersServiceImpl(ProviderRepository repository) {
        this.repository = repository;
    }

    @Override
    @Transactional(readOnly = true)
    public List<ProviderDto> findAllProviders() {
        return repository.findAll().stream()
                .map(p -> new ProviderDto(p.getId(), p.getName(), p.getOptId(), p.getSupportedMeasures()))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<ProviderDto> findByMeasure(String measureCode) {
        return repository.findAll().stream()
                .filter(p -> p.getSupportedMeasures().contains(measureCode))
                .map(p -> new ProviderDto(p.getId(), p.getName(), p.getOptId(), p.getSupportedMeasures()))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ProviderDto> findById(String id) {
        return repository.findById(id)
                .map(p -> new ProviderDto(p.getId(), p.getName(), p.getOptId(), p.getSupportedMeasures()));
    }

    @Override
    public void updateOptMeasures(String optId, List<String> measures) {
        ProviderEntity provider = repository.findAll().stream()
                .filter(p -> p.getOptId().equalsIgnoreCase(optId))
                .findFirst()
                .orElseGet(() -> new ProviderEntity("PROV-" + optId, optId, optId, measures));

        provider.updateSupportedMeasures(measures != null ? measures : List.of());
        repository.save(provider);
    }

    @Override
    @Transactional(readOnly=true)
    @org.springframework.security.access.prepost.PreAuthorize("hasAnyRole('OPT', 'OPERATORE') and #p0.equalsIgnoreCase(authentication.principal.organizationId)")
    public java.util.Map<String, com.example.demo.appointments.domain.AppointmentSettings> getAppointmentSettings(String optId) {
        return repository.findByOptId(optId).stream().findFirst()
                .map(ProviderEntity::getAppointmentSettings).orElse(java.util.Map.of());
    }

    @Override
    @org.springframework.security.access.prepost.PreAuthorize("hasAnyRole('OPT', 'OPERATORE') and #p0.equalsIgnoreCase(authentication.principal.organizationId)")
    public void updateAppointmentSettings(String optId, String measureCode, com.example.demo.appointments.domain.AppointmentSettings settings) {
        var provider=repository.findByOptId(optId).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Erogatore non trovato: associa prima una misura."));
        provider.updateAppointmentSettings(measureCode, settings);
        repository.save(provider);
    }
}
