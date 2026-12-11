package com.example.demo.organizations.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "organizations")
public class Organization {

    @Id
    @Column(length = 50)
    private String id;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false, length = 50)
    private String type; // BANCO, OPT, OPERATORE

    @jakarta.persistence.Embedded
    private OfficeLocation office;

    public OfficeLocation getOffice() { return office; }
    public void updateOffice(OfficeLocation office) { this.office = java.util.Objects.requireNonNull(office); }

    protected Organization() {
    }

    public Organization(String id, String name, String type) {
        this.id = id;
        this.name = name;
        this.type = type;
    }

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getType() {
        return type;
    }
}
