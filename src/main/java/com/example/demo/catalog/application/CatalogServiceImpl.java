package com.example.demo.catalog.application;

import com.example.demo.catalog.api.CatalogApi;
import com.example.demo.catalog.api.MeasureDto;
import com.example.demo.catalog.domain.CatalogMeasure;
import com.example.demo.catalog.infrastructure.CatalogMeasureRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
@Transactional
public class CatalogServiceImpl implements CatalogApi {

    private final CatalogMeasureRepository repository;

    public CatalogServiceImpl(CatalogMeasureRepository repository) {
        this.repository = repository;
    }

    @Override
    @Transactional(readOnly = true)
    public List<MeasureDto> findActiveMeasures() {
        return repository.findByActiveTrue().stream()
                .map(m -> new MeasureDto(m.getCode(), m.getTitle(), m.getDescription(), m.isActive()))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<MeasureDto> findAllMeasures() {
        return repository.findAll().stream()
                .map(m -> new MeasureDto(m.getCode(), m.getTitle(), m.getDescription(), m.isActive()))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<MeasureDto> findByCode(String code) {
        return repository.findById(code)
                .map(m -> new MeasureDto(m.getCode(), m.getTitle(), m.getDescription(), m.isActive()));
    }

    @Override
    public void createMeasure(String code, String title, String description, boolean active) {
        if (code == null || code.isBlank()) {
            throw new IllegalArgumentException("Il codice della misura e obbligatorio.");
        }
        if (title == null || title.isBlank()) {
            throw new IllegalArgumentException("Il titolo della misura e obbligatorio.");
        }

        String cleanCode = code.trim().toUpperCase();
        if (repository.existsById(cleanCode)) {
            throw new IllegalArgumentException("Il codice misura '" + cleanCode + "' e gia esistente nel catalogo.");
        }

        CatalogMeasure measure = new CatalogMeasure(
                cleanCode,
                title.trim(),
                description != null ? description.trim() : "",
                active
        );
        repository.save(measure);
    }

    @Override
    public void updateMeasure(String code, String title, String description, boolean active) {
        if (title == null || title.isBlank()) {
            throw new IllegalArgumentException("Il titolo della misura e obbligatorio.");
        }

        CatalogMeasure measure = repository.findById(code)
                .orElseThrow(() -> new IllegalArgumentException("Misura con codice '" + code + "' non trovata."));

        measure.update(title.trim(), description != null ? description.trim() : "", active);
        repository.save(measure);
    }

    @Override
    public void deleteMeasure(String code) {
        if (!repository.existsById(code)) {
            throw new IllegalArgumentException("Misura con codice '" + code + "' non trovata.");
        }
        repository.deleteById(code);
    }
}
