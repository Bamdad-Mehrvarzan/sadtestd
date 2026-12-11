package com.example.demo.catalog.infrastructure;

import com.example.demo.catalog.domain.CatalogMeasure;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface CatalogMeasureRepository extends JpaRepository<CatalogMeasure, String> {
    List<CatalogMeasure> findByActiveTrue();
}
