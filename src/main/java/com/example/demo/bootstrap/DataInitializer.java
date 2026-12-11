package com.example.demo.bootstrap;

import com.example.demo.catalog.domain.CatalogMeasure;
import com.example.demo.catalog.infrastructure.CatalogMeasureRepository;
import com.example.demo.identity.api.UserRole;
import com.example.demo.identity.domain.UserEntity;
import com.example.demo.identity.infrastructure.UserRepository;
import com.example.demo.organizations.domain.Organization;
import com.example.demo.organizations.infrastructure.OrganizationRepository;
import com.example.demo.providers.domain.ProviderEntity;
import com.example.demo.providers.infrastructure.ProviderRepository;
import com.example.demo.requests.domain.ServiceRequest;
import com.example.demo.requests.domain.ServiceRequestRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Component
public class DataInitializer implements CommandLineRunner {

    private final OrganizationRepository organizationRepository;
    private final CatalogMeasureRepository measureRepository;
    private final ProviderRepository providerRepository;
    private final ServiceRequestRepository requestRepository;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JdbcTemplate jdbcTemplate;

    public DataInitializer(OrganizationRepository organizationRepository,
                           CatalogMeasureRepository measureRepository,
                           ProviderRepository providerRepository,
                           ServiceRequestRepository requestRepository,
                           UserRepository userRepository,
                           PasswordEncoder passwordEncoder,
                           JdbcTemplate jdbcTemplate) {
        this.organizationRepository = organizationRepository;
        this.measureRepository = measureRepository;
        this.providerRepository = providerRepository;
        this.requestRepository = requestRepository;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    @Transactional
    public void run(String... args) {
        fixDbConstraints();
        initCatalogMeasures();
        initOrganizations();
        // Add demo offices only when absent. Never overwrite an existing office or any ticket.
        organizationRepository.findAll().stream()
                .filter(org -> ("OPT".equals(org.getType()) || "OPERATORE".equals(org.getType())) && org.getOffice() == null)
                .forEach(org -> { org.updateOffice(com.example.demo.geography.DemoOffices.forOrganization(org.getId()));
                    organizationRepository.save(org); });
        initProviders();
        initUsers();
        initRequests();

        System.out.println(">>> [PICUS DEMO] Database H2 persistente su disco pronto: misure (MIS-01..MIS-12) e OPT (OPT-01..OPT-20) popolate con successo.");
    }

    /** Aggiorna solo i vecchi CHECK sugli enum, preservando gli altri vincoli. */
    private void fixDbConstraints() {
        List<LegacyConstraint> constraints = jdbcTemplate.query("""
                SELECT tc.TABLE_SCHEMA, tc.TABLE_NAME, tc.CONSTRAINT_NAME, cc.CHECK_CLAUSE
                FROM INFORMATION_SCHEMA.TABLE_CONSTRAINTS tc
                JOIN INFORMATION_SCHEMA.CHECK_CONSTRAINTS cc
                  ON tc.CONSTRAINT_CATALOG = cc.CONSTRAINT_CATALOG
                 AND tc.CONSTRAINT_SCHEMA = cc.CONSTRAINT_SCHEMA
                 AND tc.CONSTRAINT_NAME = cc.CONSTRAINT_NAME
                WHERE tc.TABLE_SCHEMA = CURRENT_SCHEMA()
                  AND tc.TABLE_NAME IN ('USERS', 'ORGANIZATIONS')
                  AND tc.CONSTRAINT_TYPE = 'CHECK'
                """, (rs, rowNum) -> new LegacyConstraint(rs.getString(1), rs.getString(2),
                rs.getString(3), rs.getString(4)));

        for (LegacyConstraint constraint : constraints) {
            String column = "USERS".equals(constraint.table()) ? "ROLE" : "TYPE";
            String clause = constraint.clause().trim();
            // Non rimuovere CHECK su altre colonne o CHECK con regole aggiuntive.
            if (!clause.matches("(?s)\\\"" + column + "\\\" IN\\s*\\([^()]+\\)")
                    || clause.contains("'OPERATORE'")) {
                continue;
            }
            String values = "USERS".equals(constraint.table())
                    ? java.util.Arrays.stream(UserRole.values())
                        .map(role -> "'" + role.name() + "'")
                        .collect(java.util.stream.Collectors.joining(", "))
                    : "'BANCO', 'OPT', 'OPERATORE'";
            String table = quoteIdentifier(constraint.schema()) + "." + quoteIdentifier(constraint.table());
            // Il nuovo CHECK viene creato prima di rimuovere quello precedente.
            jdbcTemplate.execute("ALTER TABLE " + table + " ADD CONSTRAINT "
                    + quoteIdentifier(constraint.name() + "_OPERATORE")
                    + " CHECK (" + quoteIdentifier(column) + " IN (" + values + "))");
            jdbcTemplate.execute("ALTER TABLE " + table + " DROP CONSTRAINT " + quoteIdentifier(constraint.name()));
        }

        try {
            jdbcTemplate.execute("ALTER TABLE service_requests ADD COLUMN IF NOT EXISTS beneficiary_type VARCHAR(30) DEFAULT 'SINGOLO'");
            jdbcTemplate.execute("ALTER TABLE service_requests ADD COLUMN IF NOT EXISTS people_count INT DEFAULT 1");
            jdbcTemplate.execute("ALTER TABLE service_requests ADD COLUMN IF NOT EXISTS origin_municipality VARCHAR(100)");
        } catch (Exception e) {
            // Eventuali colonne o tabelle create al primo avvio
        }
    }

    private static String quoteIdentifier(String identifier) {
        return "\"" + identifier.replace("\"", "\"\"") + "\"";
    }

    private record LegacyConstraint(String schema, String table, String name, String clause) {}

    /**
     * Inizializzazione Misure di Catalogo (MIS-01 .. MIS-12)
     */
    private void initCatalogMeasures() {
        saveMeasureIfNotExists("MIS-01", "Beni di prima necessità e pacco viveri",
                "Distribuzione diretta beni alimentari e generi di prima necessità per famiglie e singoli", true);
        saveMeasureIfNotExists("MIS-02", "Materiale didattico e supporto scolastico",
                "Fornitura libri di testo, materiale didattico e sussidi per minori in età scolare", true);
        saveMeasureIfNotExists("MIS-03", "Assistenza sanitaria e farmaceutica",
                "Supporto orientamento sanitario e fornitura presidi farmaceutici d'urgenza", true);
        saveMeasureIfNotExists("MIS-04", "Mediazione linguistica e integrazione",
                "Sportello di integrazione, mediazione linguistico-culturale e orientamento alla tutela legale", true);
        saveMeasureIfNotExists("MIS-05", "Inclusione digitale e dotazione informatica",
                "Concessione in comodato d'uso di dispositivi informatici ricondizionati, connettività e alfabetizzazione digitale per studenti e famiglie", true);
        saveMeasureIfNotExists("MIS-06", "Emergenza abitativa e supporto locazione",
                "Mediazione abitativa, assistenza legale contro lo sfratto per morosità e sostegno al canone di locazione", true);
        saveMeasureIfNotExists("MIS-07", "Kit prima infanzia e cura del neonato",
                "Fornitura periodica di latte per lattanti, pannolini, omogeneizzati e articoli per l'igiene pediatrica", true);
        saveMeasureIfNotExists("MIS-08", "Vestiario, calzature e corredo domestico",
                "Raccolta e distribuzione di indumenti stagionali, coperte e biancheria essenziale per adulti e minori", true);
        saveMeasureIfNotExists("MIS-09", "Mensa sociale e pasti caldi da asporto",
                "Erogazione quotidiana di pasti caldi presso refettori territoriali o consegna domiciliare per anziani soli", true);
        saveMeasureIfNotExists("MIS-10", "Orientamento al lavoro e inclusione",
                "Bilancio delle competenze, redazione del curriculum vitae e accompagnamento verso tirocini formativi", true);
        saveMeasureIfNotExists("MIS-11", "Ascolto psicologico e sostegno familiare",
                "Colloqui di supporto psicologico di primo livello e percorsi socio-educativi per nuclei vulnerabili", true);
        saveMeasureIfNotExists("MIS-12", "Assistenza domiciliare anziani e disabili",
                "Supporto leggero alla persona, consegna farmaci a domicilio e accompagnamento presso presidi ospedalieri", true);
    }

    private void saveMeasureIfNotExists(String code, String title, String description, boolean active) {
        if (!measureRepository.existsById(code)) {
            measureRepository.save(new CatalogMeasure(code, title, description, active));
        }
    }

    /**
     * Inizializzazione Organizzazioni (BANCO, OPT-1, OPT-2, e nuove OPT-04 .. OPT-20)
     */
    private void initOrganizations() {
        // Ente centrale e OPT iniziali
        saveOrgIfNotExists("BANCO", "Banco Alimentare (Centrale)", "BANCO");
        saveOrgIfNotExists("OPT-1", "Caritas Territoriale", "OPT");
        saveOrgIfNotExists("OPT-2", "Croce Solidale", "OPT");

        // Nuove OPT accreditate (OPT-04 .. OPT-20)
        saveOrgIfNotExists("OPT-04", "Ambulatorio Popolare Medico Solidale", "OPT");
        saveOrgIfNotExists("OPT-05", "Cooperativa Sociale Orizzonti Aperti", "OPT");
        saveOrgIfNotExists("OPT-06", "Mensa del Sorriso – Opera Pia", "OPT");
        saveOrgIfNotExists("OPT-07", "Fondazione Casa e Dignità", "OPT");
        saveOrgIfNotExists("OPT-08", "Centro Educativo Il Girasole APS", "OPT");
        saveOrgIfNotExists("OPT-09", "Associazione San Vincenzo de' Paoli – Sez. Nord", "OPT");
        saveOrgIfNotExists("OPT-10", "Centro per la Famiglia Madre Teresa", "OPT");
        saveOrgIfNotExists("OPT-11", "Cooperativa Lavoro e Futuro", "OPT");
        saveOrgIfNotExists("OPT-12", "Confraternita della Misericordia Territoriale", "OPT");
        saveOrgIfNotExists("OPT-13", "Officina Digitale Solidale ODV", "OPT");
        saveOrgIfNotExists("OPT-14", "Associazione Mani Tese nel Quartiere", "OPT");
        saveOrgIfNotExists("OPT-15", "Centro Ascolto Psicologico Insieme", "OPT");
        saveOrgIfNotExists("OPT-16", "Parrocchia Santa Maria della Speranza", "OPT");
        saveOrgIfNotExists("OPT-17", "Presidio Farmaceutico San Camillo", "OPT");
        saveOrgIfNotExists("OPT-18", "Associazione Ponti Culturali", "OPT");
        saveOrgIfNotExists("OPT-19", "Unità di Strada Cuore Caldo", "OPT");
        saveOrgIfNotExists("OPT-20", "Rete Solidale Valle e Territorio", "OPT");
    }

    private void saveOrgIfNotExists(String id, String name, String type) {
        if (!organizationRepository.existsById(id)) {
            organizationRepository.save(new Organization(id, name, type));
        }
    }

    /**
     * Inizializzazione Capacità Erogativa (Modulo Providers / Misure Accreditate)
     */
    private void initProviders() {
        saveProviderIfNotExists("PROV-OPT1", "Caritas Territoriale", "OPT-1", List.of("MIS-01", "MIS-02"));
        saveProviderIfNotExists("PROV-OPT2", "Croce Solidale", "OPT-2", List.of("MIS-03"));

        saveProviderIfNotExists("PROV-OPT04", "Ambulatorio Popolare Medico Solidale", "OPT-04", List.of("MIS-03", "MIS-12"));
        saveProviderIfNotExists("PROV-OPT05", "Cooperativa Sociale Orizzonti Aperti", "OPT-05", List.of("MIS-04", "MIS-06"));
        saveProviderIfNotExists("PROV-OPT06", "Mensa del Sorriso – Opera Pia", "OPT-06", List.of("MIS-01", "MIS-08", "MIS-09"));
        saveProviderIfNotExists("PROV-OPT07", "Fondazione Casa e Dignità", "OPT-07", List.of("MIS-06", "MIS-10"));
        saveProviderIfNotExists("PROV-OPT08", "Centro Educativo Il Girasole APS", "OPT-08", List.of("MIS-02", "MIS-05", "MIS-11"));
        saveProviderIfNotExists("PROV-OPT09", "Associazione San Vincenzo de' Paoli – Sez. Nord", "OPT-09", List.of("MIS-01", "MIS-08", "MIS-12"));
        saveProviderIfNotExists("PROV-OPT10", "Centro per la Famiglia Madre Teresa", "OPT-10", List.of("MIS-01", "MIS-07", "MIS-11"));
        saveProviderIfNotExists("PROV-OPT11", "Cooperativa Lavoro e Futuro", "OPT-11", List.of("MIS-04", "MIS-10"));
        saveProviderIfNotExists("PROV-OPT12", "Confraternita della Misericordia Territoriale", "OPT-12", List.of("MIS-03", "MIS-09", "MIS-12"));
        saveProviderIfNotExists("PROV-OPT13", "Officina Digitale Solidale ODV", "OPT-13", List.of("MIS-02", "MIS-05"));
        saveProviderIfNotExists("PROV-OPT14", "Associazione Mani Tese nel Quartiere", "OPT-14", List.of("MIS-01", "MIS-08"));
        saveProviderIfNotExists("PROV-OPT15", "Centro Ascolto Psicologico Insieme", "OPT-15", List.of("MIS-10", "MIS-11"));
        saveProviderIfNotExists("PROV-OPT16", "Parrocchia Santa Maria della Speranza", "OPT-16", List.of("MIS-01", "MIS-02", "MIS-08"));
        saveProviderIfNotExists("PROV-OPT17", "Presidio Farmaceutico San Camillo", "OPT-17", List.of("MIS-03", "MIS-07"));
        saveProviderIfNotExists("PROV-OPT18", "Associazione Ponti Culturali", "OPT-18", List.of("MIS-02", "MIS-04", "MIS-05"));
        saveProviderIfNotExists("PROV-OPT19", "Unità di Strada Cuore Caldo", "OPT-19", List.of("MIS-01", "MIS-08", "MIS-09"));
        saveProviderIfNotExists("PROV-OPT20", "Rete Solidale Valle e Territorio", "OPT-20", List.of("MIS-01", "MIS-05", "MIS-10", "MIS-12"));
    }

    private void saveProviderIfNotExists(String id, String name, String optId, List<String> measures) {
        if (!providerRepository.existsById(id)) {
            providerRepository.save(new ProviderEntity(id, name, optId, measures));
        }
    }

    /**
     * Inizializzazione Utenze (Accesso Operatori per ciascuna OPT e Banco)
     */
    private void initUsers() {
        String encodedPassword = passwordEncoder.encode("password");

        saveUserIfNotExists("banco", encodedPassword, UserRole.BANCO, "BANCO");
        saveUserIfNotExists("opt1", encodedPassword, UserRole.OPT, "OPT-1");
        saveUserIfNotExists("opt2", encodedPassword, UserRole.OPT, "OPT-2");

        for (int i = 4; i <= 20; i++) {
            String optCode = String.format("OPT-%02d", i);
            String username = String.format("opt%02d", i);
            saveUserIfNotExists(username, encodedPassword, UserRole.OPT, optCode);
        }
    }

    private void saveUserIfNotExists(String username, String password, UserRole role, String organizationId) {
        if (!userRepository.existsById(username.toLowerCase().trim())) {
            userRepository.save(new UserEntity(username, password, role, organizationId));
        }
    }

    /**
     * Inizializzazione Richieste di Servizio Esemplificative
     */
    private void initRequests() {
        if (!requestRepository.findAll().isEmpty()) {
            return;
        }

        // 1. Richiesta inviata da Caritas (OPT-1), in attesa di presa in carico dal Banco
        ServiceRequest req1 = new ServiceRequest(
                "REQ-2026-001",
                "OPT-1",
                "MIS-01",
                "Supporto alimentare per nucleo di 4 componenti (2 minori).",
                "NUCLEO_FAMILIARE",
                4,
                "Napoli"
        );
        requestRepository.save(req1);

        // 2. Richiesta presa in carico dal Banco e assegnata a Caritas (OPT-1) per supporto scolastico
        ServiceRequest req2 = new ServiceRequest(
                "REQ-2026-002",
                "OPT-1",
                "MIS-02",
                "Materiale didattico per studente scuola secondaria.",
                "SINGOLO",
                1,
                "Caserta"
        );
        req2.startReview();
        req2.assignProvider("OPT-1");
        requestRepository.save(req2);

        // 3. Richiesta completata: incarico eseguito dagli operatori Caritas (OPT-1)
        ServiceRequest req3 = new ServiceRequest(
                "REQ-2026-003",
                "OPT-1",
                "MIS-01",
                "Beni di prima necessità per anziano solo.",
                "SINGOLO",
                1,
                "Napoli"
        );
        req3.startReview();
        req3.assignProvider("OPT-1");
        req3.acceptAssignment();
        req3.confirmAppointment(new com.example.demo.appointments.domain.Appointment("OPT-1",
                com.example.demo.appointments.domain.AppointmentMode.IN_SEDE,
                com.example.demo.appointments.domain.Appointment.now().plusMinutes(1), null, null,
                "Sede demo, Napoli", "Appuntamento dimostrativo"));
        req3.complete("Beni consegnati a domicilio dagli operatori con cadenza programmata.");
        requestRepository.save(req3);

        // 4. Richiesta completata: incarico eseguito dai volontari della Croce Solidale (OPT-2)
        ServiceRequest req4 = new ServiceRequest(
                "REQ-2026-004",
                "OPT-2",
                "MIS-03",
                "Fornitura presidi sanitari e supporto farmaceutico per paziente non deambulante.",
                "SINGOLO",
                1,
                "Salerno"
        );
        req4.startReview();
        req4.assignProvider("OPT-2");
        req4.acceptAssignment();
        req4.confirmAppointment(new com.example.demo.appointments.domain.Appointment("OPT-2",
                com.example.demo.appointments.domain.AppointmentMode.IN_SEDE,
                com.example.demo.appointments.domain.Appointment.now().plusMinutes(1), null, null,
                "Sede demo, Salerno", "Appuntamento dimostrativo"));
        req4.complete("Presidi e medicinali recapitati a domicilio dai volontari sanitari.");
        requestRepository.save(req4);

        // 5. Richiesta inviata da Croce Solidale (OPT-2), affidata a Caritas (OPT-1) per pacco viveri
        ServiceRequest req5 = new ServiceRequest(
                "REQ-2026-005",
                "OPT-2",
                "MIS-01",
                "Pacco viveri per nucleo monoparentale con neonato.",
                "NUCLEO_FAMILIARE",
                2,
                "Aversa"
        );
        req5.startReview();
        req5.assignProvider("OPT-1");
        requestRepository.save(req5);

        // 6. Richiesta inviata da Caritas (OPT-1), affidata a Croce Solidale (OPT-2) per presidio sanitario
        ServiceRequest req6 = new ServiceRequest(
                "REQ-2026-006",
                "OPT-1",
                "MIS-03",
                "Assistenza farmaceutica e fornitura ausili per persona anziana priva di rete familiare.",
                "SINGOLO",
                1,
                "Torre del Greco"
        );
        req6.startReview();
        req6.assignProvider("OPT-2");
        requestRepository.save(req6);

        // 7. Flusso Esempio dal prospetto: Richiesta MIS-07 inviata da OPT-06 (Mensa del Sorriso) per presidi pediatrici
        ServiceRequest req7 = new ServiceRequest(
                "REQ-2026-007",
                "OPT-06",
                "MIS-07",
                "Fornitura latte per lattanti, pannolini e generi di prima infanzia per nucleo fragile con neonato.",
                "NUCLEO_FAMILIARE",
                3,
                "Pozzuoli"
        );
        req7.startReview();
        req7.assignProvider("OPT-10"); // Assegnata a Centro per la Famiglia Madre Teresa (accreditata MIS-07)
        requestRepository.save(req7);
    }
}
