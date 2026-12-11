package com.example.demo.requests.infrastructure;

import com.example.demo.requests.domain.ServiceRequest;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface SpringDataServiceRequestRepository extends JpaRepository<ServiceRequest, Long> {
    List<ServiceRequest> findByOptId(String optId);
    List<ServiceRequest> findByAssignedProviderOptId(String assignedProviderOptId);
    Optional<ServiceRequest> findByCode(String code);
}
