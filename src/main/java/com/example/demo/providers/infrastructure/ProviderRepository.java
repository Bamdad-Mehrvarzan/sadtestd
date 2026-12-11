package com.example.demo.providers.infrastructure;

import com.example.demo.providers.domain.ProviderEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ProviderRepository extends JpaRepository<ProviderEntity, String> {
    List<ProviderEntity> findByOptId(String optId);
}
