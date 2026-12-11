package com.example.demo.bootstrap;

import com.example.demo.catalog.infrastructure.CatalogMeasureRepository;
import com.example.demo.identity.infrastructure.UserRepository;
import com.example.demo.organizations.infrastructure.OrganizationRepository;
import com.example.demo.providers.infrastructure.ProviderRepository;
import com.example.demo.requests.domain.ServiceRequest;
import com.example.demo.requests.domain.ServiceRequestRepository;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DataInitializerConstraintsTest {
    @Test
    void migratesLegacyEnumsWithoutDroppingOtherChecksAndCanRunTwice() {
        var source = new SingleConnectionDataSource(
                "jdbc:h2:mem:migration_" + UUID.randomUUID(), "sa", "", true);
        try {
            var jdbc = new JdbcTemplate(source);
            jdbc.execute("CREATE TABLE users (role VARCHAR(50) NOT NULL, CONSTRAINT legacy_role CHECK (role IN ('BANCO', 'OPT')))");
            jdbc.execute("CREATE TABLE organizations (type VARCHAR(50), name VARCHAR(50), "
                    + "CONSTRAINT legacy_type CHECK (type IN ('BANCO', 'OPT')), "
                    + "CONSTRAINT valid_name CHECK (CHAR_LENGTH(name) > 0))");
            var requests = mock(ServiceRequestRepository.class);
            when(requests.findAll()).thenReturn(List.of(new ServiceRequest("REQ-1", "OPT-1", "MIS-01", "")));
            var initializer = new DataInitializer(mock(OrganizationRepository.class), mock(CatalogMeasureRepository.class),
                    mock(ProviderRepository.class), requests, mock(UserRepository.class), mock(PasswordEncoder.class), jdbc);

            initializer.run();
            initializer.run();

            assertDoesNotThrow(() -> jdbc.update("INSERT INTO users VALUES ('OPERATORE')"));
            assertDoesNotThrow(() -> jdbc.update("INSERT INTO organizations VALUES ('OPERATORE', 'Professionista')"));
            assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("INSERT INTO users VALUES ('INVALID')"));
            assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("INSERT INTO organizations VALUES ('INVALID', 'Ente')"));
            assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("INSERT INTO organizations VALUES ('OPT', '')"));
        } finally {
            source.destroy();
        }
    }
}
