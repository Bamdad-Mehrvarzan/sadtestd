package com.example.demo.organizations.api;

import com.example.demo.organizations.domain.OfficeLocation;

public record OrganizationDto(String id, String name, String type, OfficeLocation office) {
    public OrganizationDto(String id, String name, String type) { this(id, name, type, null); }
}
