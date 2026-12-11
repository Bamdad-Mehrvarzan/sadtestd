package com.example.demo.organizations.api;

import java.util.List;
import java.util.Optional;

public interface OrganizationApi {
    List<OrganizationDto> findAllOrganizations();
    Optional<OrganizationDto> findById(String id);
}
