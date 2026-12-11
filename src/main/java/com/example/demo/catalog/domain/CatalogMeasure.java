package com.example.demo.catalog.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "catalog_measures")
public class CatalogMeasure {

    @Id
    @Column(length = 50)
    private String code;

    @Column(nullable = false)
    private String title;

    @Column(length = 1000)
    private String description;

    @Column(nullable = false)
    private boolean active;

    protected CatalogMeasure() {
    }

    public CatalogMeasure(String code, String title, String description, boolean active) {
        this.code = code;
        this.title = title;
        this.description = description;
        this.active = active;
    }

    public String getCode() {
        return code;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public boolean isActive() {
        return active;
    }

    public void update(String title, String description, boolean active) {
        this.title = title;
        this.description = description;
        this.active = active;
    }
}
