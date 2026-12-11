package com.example.demo.requests.domain;

import java.util.List;
import java.util.Optional;

public interface ServiceRequestRepository {
    ServiceRequest save(ServiceRequest request);
    Optional<ServiceRequest> findById(Long id);
    Optional<ServiceRequest> findByCode(String code);
    List<ServiceRequest> findAll();
    List<ServiceRequest> findByOptId(String optId);
    List<ServiceRequest> findByAssignedProviderOptId(String assignedProviderOptId);
    void deleteById(Long id);
}
