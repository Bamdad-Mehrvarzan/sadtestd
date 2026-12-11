package com.example.demo.catalog.api;

import java.util.List;
import java.util.Optional;

public interface CatalogApi {
    List<MeasureDto> findActiveMeasures();
    
    default List<MeasureDto> findAllMeasures() {
        return findActiveMeasures();
    }

    Optional<MeasureDto> findByCode(String code);

    default void createMeasure(String code, String title, String description, boolean active) {
        throw new UnsupportedOperationException();
    }

    default void updateMeasure(String code, String title, String description, boolean active) {
        throw new UnsupportedOperationException();
    }

    default void deleteMeasure(String code) {
        throw new UnsupportedOperationException();
    }
}
