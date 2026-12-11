package com.example.demo.catalog;

import com.example.demo.catalog.api.MeasureDto;
import com.example.demo.catalog.application.CatalogServiceImpl;
import com.example.demo.catalog.domain.CatalogMeasure;
import com.example.demo.catalog.infrastructure.CatalogMeasureRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@DisplayName("Test Gestione Catalogo Misure e Servizi")
class CatalogServiceTest {

    private CatalogMeasureRepository repository;
    private CatalogServiceImpl service;

    @BeforeEach
    void setUp() {
        repository = mock(CatalogMeasureRepository.class);
        service = new CatalogServiceImpl(repository);
    }

    @Test
    @DisplayName("Creazione nuova misura con successo")
    void testCreateMeasureSuccess() {
        when(repository.existsById("MIS-04")).thenReturn(false);

        service.createMeasure("mis-04", "Orientamento linguistico", "Mediazione e supporto", true);

        ArgumentCaptor<CatalogMeasure> captor = ArgumentCaptor.forClass(CatalogMeasure.class);
        verify(repository).save(captor.capture());
        assertEquals("MIS-04", captor.getValue().getCode());
        assertEquals("Orientamento linguistico", captor.getValue().getTitle());
        assertTrue(captor.getValue().isActive());
    }

    @Test
    @DisplayName("Errore: rifiuta codice misura duplicato")
    void testCreateDuplicateMeasureThrows() {
        when(repository.existsById("MIS-01")).thenReturn(true);

        assertThrows(IllegalArgumentException.class, () ->
                service.createMeasure("MIS-01", "Altra misura", "Desc", true)
        );
    }

    @Test
    @DisplayName("Modifica misura esistente")
    void testUpdateMeasureSuccess() {
        CatalogMeasure existing = new CatalogMeasure("MIS-01", "Pacco Base", "Descrizione", true);
        when(repository.findById("MIS-01")).thenReturn(Optional.of(existing));

        service.updateMeasure("MIS-01", "Pacco Completo Famiglie", "Nuova descrizione", false);

        assertEquals("Pacco Completo Famiglie", existing.getTitle());
        assertEquals("Nuova descrizione", existing.getDescription());
        assertFalse(existing.isActive());
        verify(repository).save(existing);
    }

    @Test
    @DisplayName("Eliminazione misura dal catalogo")
    void testDeleteMeasureSuccess() {
        when(repository.existsById("MIS-99")).thenReturn(true);

        service.deleteMeasure("MIS-99");
        verify(repository).deleteById("MIS-99");
    }
}
