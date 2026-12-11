package com.example.demo.organizations.application;

import com.example.demo.organizations.api.OrganizationApi;
import com.example.demo.organizations.api.OrganizationDto;
import com.example.demo.organizations.infrastructure.OrganizationRepository;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

@Service
public class OrganizationServiceImpl implements OrganizationApi {

    private final OrganizationRepository repository;

    public OrganizationServiceImpl(OrganizationRepository repository) {
        this.repository = repository;
    }

    @Override
    public List<OrganizationDto> findAllOrganizations() {
        return repository.findAll().stream()
                .map(org -> new OrganizationDto(org.getId(), org.getName(), org.getType(), org.getOffice()))
                .toList();
    }

    @Override
    public Optional<OrganizationDto> findById(String id) {
        return repository.findById(id)
                .map(org -> new OrganizationDto(org.getId(), org.getName(), org.getType(), org.getOffice()));
    }
}
