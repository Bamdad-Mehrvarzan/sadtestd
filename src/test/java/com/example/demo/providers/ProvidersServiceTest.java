package com.example.demo.providers;

import com.example.demo.providers.application.ProvidersServiceImpl;
import com.example.demo.providers.domain.ProviderEntity;
import com.example.demo.providers.infrastructure.ProviderRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@DisplayName("Test Gestione Competenze e Misure dell'OPT")
class ProvidersServiceTest {

    private ProviderRepository repository;
    private ProvidersServiceImpl service;

    @BeforeEach
    void setUp() {
        repository = mock(ProviderRepository.class);
        service = new ProvidersServiceImpl(repository);
    }

    @Test
    @DisplayName("L'OPT aggiorna le proprie misure accreditate")
    void testUpdateOptMeasuresSuccess() {
        ProviderEntity existing = new ProviderEntity("PROV-OPT-1", "Caritas Territoriale", "OPT-1", List.of("MIS-01"));
        when(repository.findAll()).thenReturn(List.of(existing));

        service.updateOptMeasures("OPT-1", List.of("MIS-01", "MIS-02", "MIS-03"));

        assertEquals(List.of("MIS-01", "MIS-02", "MIS-03"), existing.getSupportedMeasures());
        verify(repository).save(existing);
    }

    @Test
    @DisplayName("L'OPT configura le misure per la prima volta")
    void testUpdateOptMeasuresCreatesProviderIfMissing() {
        when(repository.findAll()).thenReturn(List.of());

        service.updateOptMeasures("OPT-3", List.of("MIS-02"));

        ArgumentCaptor<ProviderEntity> captor = ArgumentCaptor.forClass(ProviderEntity.class);
        verify(repository).save(captor.capture());
        assertEquals("OPT-3", captor.getValue().getOptId());
        assertEquals(List.of("MIS-02"), captor.getValue().getSupportedMeasures());
    }
}
