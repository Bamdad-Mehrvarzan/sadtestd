package com.example.demo.organizations;

import com.example.demo.identity.api.UserRole;
import com.example.demo.identity.domain.UserEntity;
import com.example.demo.identity.infrastructure.UserRepository;
import com.example.demo.organizations.application.OptRegistrationService;
import com.example.demo.organizations.domain.Organization;
import com.example.demo.organizations.infrastructure.OrganizationRepository;
import com.example.demo.providers.domain.ProviderEntity;
import com.example.demo.providers.infrastructure.ProviderRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@DisplayName("Test Registrazione Nuova OPT da parte del Banco")
class OptRegistrationServiceTest {

    private OrganizationRepository organizationRepository;
    private ProviderRepository providerRepository;
    private UserRepository userRepository;
    private PasswordEncoder passwordEncoder;
    private OptRegistrationService service;

    @BeforeEach
    void setUp() {
        organizationRepository = mock(OrganizationRepository.class);
        providerRepository = mock(ProviderRepository.class);
        userRepository = mock(UserRepository.class);
        passwordEncoder = mock(PasswordEncoder.class);

        when(passwordEncoder.encode(anyString())).thenAnswer(inv -> "encoded_" + inv.getArgument(0));

        service = new OptRegistrationService(organizationRepository, providerRepository, userRepository, passwordEncoder);
    }

    @Test
    @DisplayName("Registrazione lecita: salva Organization, Provider ed Utente con password cifrata")
    void testRegisterNewOptSuccess() {
        when(organizationRepository.existsById("OPT-3")).thenReturn(false);
        when(userRepository.existsById("opt3")).thenReturn(false);

        service.registerNewOpt("OPT-3", "Misericordia Solidale", "opt3", "segreta123");

        // 1. Verifica Organizzazione salvata
        ArgumentCaptor<Organization> orgCaptor = ArgumentCaptor.forClass(Organization.class);
        verify(organizationRepository).save(orgCaptor.capture());
        assertEquals("OPT-3", orgCaptor.getValue().getId());
        assertEquals("Misericordia Solidale", orgCaptor.getValue().getName());
        assertEquals("OPT", orgCaptor.getValue().getType());

        // 2. Verifica Provider inizializzato (misure vuote all'inizio)
        ArgumentCaptor<ProviderEntity> provCaptor = ArgumentCaptor.forClass(ProviderEntity.class);
        verify(providerRepository).save(provCaptor.capture());
        assertEquals("OPT-3", provCaptor.getValue().getOptId());
        assertTrue(provCaptor.getValue().getSupportedMeasures().isEmpty());

        // 3. Verifica Utente salvato su DB con password cifrata
        ArgumentCaptor<UserEntity> userCaptor = ArgumentCaptor.forClass(UserEntity.class);
        verify(userRepository).save(userCaptor.capture());
        assertEquals("opt3", userCaptor.getValue().getUsername());
        assertEquals("encoded_segreta123", userCaptor.getValue().getPassword());
        assertEquals(UserRole.OPT, userCaptor.getValue().getRole());
        assertEquals("OPT-3", userCaptor.getValue().getOrganizationId());
    }

    @Test
    @DisplayName("Errore: rifiuta codice OPT già esistente")
    void testDuplicateOptIdThrows() {
        when(organizationRepository.existsById("OPT-1")).thenReturn(true);

        assertThrows(IllegalArgumentException.class, () ->
                service.registerNewOpt("OPT-1", "Caritas Copia", "opt_copia", "password")
        );
        verifyNoInteractions(userRepository);
    }

    @Test
    @DisplayName("Errore: rifiuta username già utilizzato nel sistema")
    void testDuplicateUsernameThrows() {
        when(organizationRepository.existsById("OPT-3")).thenReturn(false);
        when(userRepository.existsById("opt1")).thenReturn(true);

        assertThrows(IllegalArgumentException.class, () ->
                service.registerNewOpt("OPT-3", "Nuova OPT", "opt1", "password")
        );
    }

    @Test
    @DisplayName("Registrazione operatore autonomo: crea entità indipendente, provider per misure ed utente OPERATORE")
    void testRegisterIndependentOperatorSuccess() {
        when(organizationRepository.existsById("OP-01")).thenReturn(false);
        when(userRepository.existsById("mario_rossi")).thenReturn(false);

        service.registerNewIndependentOperator("OP-01", "Dott. Mario Rossi", "mario_rossi", "op_pass");

        // 1. Organization creata come OPERATORE autonomo
        ArgumentCaptor<Organization> orgCaptor = ArgumentCaptor.forClass(Organization.class);
        verify(organizationRepository).save(orgCaptor.capture());
        assertEquals("OP-01", orgCaptor.getValue().getId());
        assertEquals("Dott. Mario Rossi", orgCaptor.getValue().getName());
        assertEquals("OPERATORE", orgCaptor.getValue().getType());

        // 2. Provider indipendente per selezione competenze e assegnazione incarichi
        ArgumentCaptor<ProviderEntity> provCaptor = ArgumentCaptor.forClass(ProviderEntity.class);
        verify(providerRepository).save(provCaptor.capture());
        assertEquals("OP-01", provCaptor.getValue().getOptId());

        // 3. Utenza operatore
        ArgumentCaptor<UserEntity> userCaptor = ArgumentCaptor.forClass(UserEntity.class);
        verify(userRepository).save(userCaptor.capture());
        assertEquals("mario_rossi", userCaptor.getValue().getUsername());
        assertEquals("encoded_op_pass", userCaptor.getValue().getPassword());
        assertEquals(UserRole.OPERATORE, userCaptor.getValue().getRole());
        assertEquals("OP-01", userCaptor.getValue().getOrganizationId());
    }
}
