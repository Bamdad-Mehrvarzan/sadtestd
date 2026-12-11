package com.example.demo.organizations.application;

import com.example.demo.identity.api.UserRole;
import com.example.demo.identity.domain.UserEntity;
import com.example.demo.identity.infrastructure.UserRepository;
import com.example.demo.organizations.domain.Organization;
import com.example.demo.organizations.infrastructure.OrganizationRepository;
import com.example.demo.providers.domain.ProviderEntity;
import com.example.demo.providers.infrastructure.ProviderRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional
public class OptRegistrationService {

    private final OrganizationRepository organizationRepository;
    private final ProviderRepository providerRepository;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public OptRegistrationService(OrganizationRepository organizationRepository,
                                  ProviderRepository providerRepository,
                                  UserRepository userRepository,
                                  PasswordEncoder passwordEncoder) {
        this.organizationRepository = organizationRepository;
        this.providerRepository = providerRepository;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    public void registerNewOpt(String optIdRaw, String optNameRaw, String usernameRaw, String password) {
        registerNewOpt(optIdRaw, optNameRaw, usernameRaw, password, null);
    }

    public void registerNewOpt(String optIdRaw, String optNameRaw, String usernameRaw, String password, com.example.demo.organizations.domain.OfficeLocation office) {
        if (optIdRaw == null || optIdRaw.isBlank()) {
            throw new IllegalArgumentException("Il codice identificativo dell'OPT non puo essere vuoto.");
        }
        if (optNameRaw == null || optNameRaw.isBlank()) {
            throw new IllegalArgumentException("Il nome dell'organizzazione non puo essere vuoto.");
        }
        if (usernameRaw == null || usernameRaw.isBlank()) {
            throw new IllegalArgumentException("Lo username dell'operatore non puo essere vuoto.");
        }
        if (password == null || password.isBlank()) {
            throw new IllegalArgumentException("La password non puo essere vuota.");
        }

        String optId = optIdRaw.trim().toUpperCase();
        String optName = optNameRaw.trim();
        String username = usernameRaw.trim().toLowerCase();

        if (organizationRepository.existsById(optId)) {
            throw new IllegalArgumentException("Il codice identificativo '" + optId + "' e gia assegnato a un'altra organizzazione.");
        }
        if (userRepository.existsById(username)) {
            throw new IllegalArgumentException("Lo username '" + username + "' e gia utilizzato nel sistema.");
        }

        // 1. Salva l'Organizzazione nel DB
        Organization org = new Organization(optId, optName, "OPT");
        org.updateOffice(office != null ? office : com.example.demo.geography.DemoOffices.forOrganization(org.getId()));
        organizationRepository.save(org);

        // 2. Inizializza l'accreditamento dell'OPT (le misure saranno indicate autonomamente dall'OPT)
        ProviderEntity provider = new ProviderEntity("PROV-" + optId, optName, optId, List.of());
        providerRepository.save(provider);

        // 3. Crea l'utenza operatore nel DB con password cifrata
        String encodedPassword = passwordEncoder.encode(password);
        UserEntity user = new UserEntity(username, encodedPassword, UserRole.OPT, optId);
        userRepository.save(user);
    }

    /**
     * Registra un nuovo Operatore autonomo / esterno (persona a partita IVA indipendente).
     * Ha la propria anagrafica autonoma, la propria capacità erogativa (provider) e utenza con ruolo OPERATORE.
     */
    public void registerNewIndependentOperator(String operatorIdRaw, String operatorNameRaw, String usernameRaw, String password) {
        registerNewIndependentOperator(operatorIdRaw, operatorNameRaw, usernameRaw, password, null);
    }

    public void registerNewIndependentOperator(String operatorIdRaw, String operatorNameRaw, String usernameRaw, String password, com.example.demo.organizations.domain.OfficeLocation office) {
        if (operatorIdRaw == null || operatorIdRaw.isBlank()) {
            throw new IllegalArgumentException("Il codice identificativo dell'operatore non può essere vuoto (es. OP-01).");
        }
        if (operatorNameRaw == null || operatorNameRaw.isBlank()) {
            throw new IllegalArgumentException("Il nome/denominazione dell'operatore/P.IVA non può essere vuoto.");
        }
        if (usernameRaw == null || usernameRaw.isBlank()) {
            throw new IllegalArgumentException("Lo username non può essere vuoto.");
        }
        if (password == null || password.isBlank()) {
            throw new IllegalArgumentException("La password non può essere vuota.");
        }

        String opId = operatorIdRaw.trim().toUpperCase();
        String opName = operatorNameRaw.trim();
        String username = usernameRaw.trim().toLowerCase();

        if (organizationRepository.existsById(opId)) {
            throw new IllegalArgumentException("Il codice identificativo '" + opId + "' è già registrato nel sistema.");
        }
        if (userRepository.existsById(username)) {
            throw new IllegalArgumentException("Lo username '" + username + "' è già utilizzato nel sistema.");
        }

        // 1. Salva l'entità autonoma nel DB come OPERATORE (tipo entità OPERATORE)
        Organization org = new Organization(opId, opName, "OPERATORE");
        org.updateOffice(office != null ? office : com.example.demo.geography.DemoOffices.forOrganization(org.getId()));
        organizationRepository.save(org);

        // 2. Crea la capacità erogativa (provider indipendente) per poter essere assegnatario di misure/incarichi
        ProviderEntity provider = new ProviderEntity("PROV-" + opId, opName, opId, List.of());
        providerRepository.save(provider);

        // 3. Crea l'utenza con ruolo OPERATORE
        String encodedPassword = passwordEncoder.encode(password);
        UserEntity user = new UserEntity(username, encodedPassword, UserRole.OPERATORE, opId);
        userRepository.save(user);
    }
}
