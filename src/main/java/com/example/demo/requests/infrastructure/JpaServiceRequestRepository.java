package com.example.demo.requests.infrastructure;

import com.example.demo.requests.domain.ServiceRequest;
import com.example.demo.requests.domain.ServiceRequestRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public class JpaServiceRequestRepository implements ServiceRequestRepository {

    private final SpringDataServiceRequestRepository springDataRepo;

    public JpaServiceRequestRepository(SpringDataServiceRequestRepository springDataRepo) {
        this.springDataRepo = springDataRepo;
    }

    @Override
    public ServiceRequest save(ServiceRequest request) {
        return springDataRepo.save(request);
    }

    @Override
    public Optional<ServiceRequest> findById(Long id) {
        return springDataRepo.findById(id);
    }

    @Override
    public Optional<ServiceRequest> findByCode(String code) {
        return springDataRepo.findByCode(code);
    }

    @Override
    public List<ServiceRequest> findAll() {
        return springDataRepo.findAll();
    }

    @Override
    public List<ServiceRequest> findByOptId(String optId) {
        return springDataRepo.findByOptId(optId);
    }

    @Override
    public List<ServiceRequest> findByAssignedProviderOptId(String assignedProviderOptId) {
        return springDataRepo.findByAssignedProviderOptId(assignedProviderOptId);
    }

    @Override
    public void deleteById(Long id) {
        springDataRepo.deleteById(id);
    }
}
