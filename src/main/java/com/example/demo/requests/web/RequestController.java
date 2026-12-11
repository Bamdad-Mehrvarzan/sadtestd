package com.example.demo.requests.web;

import com.example.demo.catalog.api.CatalogApi;
import com.example.demo.catalog.api.MeasureDto;
import com.example.demo.identity.api.CurrentUser;
import com.example.demo.identity.api.IdentityApi;
import com.example.demo.organizations.api.OrganizationApi;
import com.example.demo.organizations.api.OrganizationDto;
import com.example.demo.organizations.application.OptRegistrationService;
import com.example.demo.providers.api.ProvidersApi;
import com.example.demo.requests.application.RequestNotFoundException;
import com.example.demo.requests.application.RequestService;
import com.example.demo.requests.domain.InvalidStateTransitionException;
import com.example.demo.requests.domain.ServiceRequest;
import jakarta.validation.Valid;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;

@Controller
@RequestMapping("/requests")
public class RequestController {
    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(RequestController.class);

    @org.springframework.beans.factory.annotation.Autowired
    private com.example.demo.geography.ProviderLocationService locationService;

    @org.springframework.beans.factory.annotation.Autowired
    private com.example.demo.appointments.application.OfferingAppointmentService offeringAppointments;

    private final RequestService requestService;
    private final IdentityApi identityApi;
    private final CatalogApi catalogApi;
    private final OrganizationApi organizationApi;
    private final ProvidersApi providersApi;
    private final OptRegistrationService optRegistrationService;

    public RequestController(RequestService requestService,
                             IdentityApi identityApi,
                             CatalogApi catalogApi,
                             OrganizationApi organizationApi,
                             ProvidersApi providersApi,
                             OptRegistrationService optRegistrationService) {
        this.requestService = requestService;
        this.identityApi = identityApi;
        this.catalogApi = catalogApi;
        this.organizationApi = organizationApi;
        this.providersApi = providersApi;
        this.optRegistrationService = optRegistrationService;
    }

    @ModelAttribute
    public void addCommonAttributes(Model model) {
        model.addAttribute("appointmentWeekdays",com.example.demo.appointments.web.AppointmentAvailabilityForm.dayOptions());
        model.addAttribute("appointmentTimeBands",com.example.demo.appointments.web.AppointmentAvailabilityForm.timeBandOptions());
        model.addAttribute("appointmentModes",com.example.demo.appointments.web.AppointmentAvailabilityForm.modeOptions());
        identityApi.findCurrentUser().ifPresent(user -> {
            model.addAttribute("currentUser", user);
            model.addAttribute("activeSection", user.isOperatore() ? "tasks" : "requests");
            organizationApi.findById(user.organizationId())
                    .ifPresent(org -> model.addAttribute("currentOrganizationName", org.name()));
        });
    }

    @GetMapping
    public String listRequests(Model model, @RequestParam(defaultValue = "requests") String section) {
        CurrentUser currentUser = identityApi.findCurrentUser().orElse(null);
        if (currentUser != null && currentUser.isOperatore() && "requests".equals(section)) section = "tasks";
        List<String> allowed = currentUser != null && currentUser.isBanco()
                ? List.of("home", "requests", "catalog", "organizations", "appointments", "map")
                : currentUser != null && currentUser.isOpt()
                    ? List.of("home", "requests", "tasks", "services") : List.of("home", "tasks", "services");
        if (!allowed.contains(section)) throw new AccessDeniedException("Sezione non disponibile per il tuo ruolo.");
        model.addAttribute("activeSection", section);
        model.addAttribute("sectionTitle", switch (section) {
            case "home" -> currentUser.isBanco() ? "Benvenuto nella tua area Banco"
                    : currentUser.isOpt() ? "La tua organizzazione, al lavoro" : "Il tuo spazio operativo";
            case "appointments" -> "Appuntamenti";
            case "map" -> "Mappa della rete";
            case "catalog" -> "Catalogo servizi";
            case "organizations" -> "Organizzazioni e operatori";
            case "tasks" -> currentUser.isOperatore() ? "I miei incarichi" : "Incarichi ricevuti";
            case "services" -> currentUser.isOperatore() ? "Le mie competenze" : "Servizi offerti";
            default -> currentUser.isBanco() ? "Richieste della rete" : "Le mie richieste";
        });
        if ("appointments".equals(section)) {
            var closedAppointments = requestService.getVisibleRequests().stream()
                    .filter(request -> request.getStatus() == com.example.demo.requests.domain.RequestStatus.COMPLETATA
                            && request.getAppointment() != null)
                    .sorted(java.util.Comparator.comparing((ServiceRequest request) -> request.getAppointment().getScheduledAt()).reversed())
                    .toList();
            var organizationNames = new java.util.HashMap<String, String>();
            var measureTitles = new java.util.HashMap<String, String>();
            for (var request : closedAppointments) {
                for (var code : List.of(request.getOptId(), request.getAssignedProviderOptId())) {
                    organizationNames.computeIfAbsent(code, id -> organizationApi.findById(id).map(OrganizationDto::name).orElse(id));
                }
                measureTitles.computeIfAbsent(request.getMeasureCode(), code -> catalogApi.findByCode(code).map(MeasureDto::title).orElse(code));
            }
            model.addAttribute("closedAppointments", closedAppointments);
            model.addAttribute("appointmentOrganizationNames", organizationNames);
            model.addAttribute("appointmentMeasureTitles", measureTitles);
            return "requests/appointments";
        }
        if ("map".equals(section)) {
            model.addAttribute("publicOffices", organizationApi.findAllOrganizations().stream()
                    .filter(org -> "OPT".equalsIgnoreCase(org.type()) && org.office() != null && org.office().isLocated())
                    .sorted(java.util.Comparator.comparing(OrganizationDto::name)).toList());
            return "requests/map";
        }
        model.addAttribute("measures", catalogApi.findActiveMeasures());

        if (currentUser != null && currentUser.isBanco()) {
            model.addAttribute("requests", requestService.getVisibleRequests());
            model.addAttribute("allMeasures", catalogApi.findAllMeasures());

            List<OrganizationDto> optOrgs = organizationApi.findAllOrganizations().stream()
                    .filter(org -> "OPT".equalsIgnoreCase(org.type()) || "OPERATORE".equalsIgnoreCase(org.type()))
                    .toList();
            model.addAttribute("optOrganizations", optOrgs);
            var offices = new java.util.HashMap<String, com.example.demo.organizations.domain.OfficeLocation>();
            for (var org : optOrgs) if (org.office() != null) offices.put(org.id(), org.office());
            model.addAttribute("organizationOffices", offices);

            List<OptProfileView> optProfiles = optOrgs.stream()
                    .map(org -> buildOptProfile(org.id(), org.name()))
                    .toList();
            model.addAttribute("optProfiles", optProfiles);

            if (!model.containsAttribute("registerForm")) {
                model.addAttribute("registerForm", new RegisterOptForm());
            }

        } else if (currentUser != null && currentUser.hasOptAccess()) {
            model.addAttribute("myRequests", requestService.getRequestedByMe());
            model.addAttribute("assignedTasks", requestService.getAssignedToMeAsProvider());

            List<String> mySupportedCodes = providersApi.findAllProviders().stream()
                    .filter(p -> p.optId().equalsIgnoreCase(currentUser.organizationId()))
                    .flatMap(p -> p.supportedMeasures().stream())
                    .toList();
            model.addAttribute("mySupportedCodes", mySupportedCodes);
            model.addAttribute("myAppointmentSettings", providersApi.getAppointmentSettings(currentUser.organizationId()));
        }
        if ("home".equals(section)) {
            List<ServiceRequest> visible = requestService.getVisibleRequests();
            List<ServiceRequest> assigned = currentUser.isBanco() ? List.of() : requestService.getAssignedToMeAsProvider();
            model.addAttribute("totalRequestCount", visible.size());
            model.addAttribute("incomingCount", visible.stream().filter(r -> r.getStatus() == com.example.demo.requests.domain.RequestStatus.INVIATA).count());
            model.addAttribute("reassignmentCount", visible.stream().filter(r -> !r.getStatus().isFinal()
                    && r.getAssignmentStatus() == com.example.demo.requests.domain.AssignmentStatus.RIFIUTATO).count());
            model.addAttribute("pendingAssignmentCount", assigned.stream().filter(r -> r.getStatus() == com.example.demo.requests.domain.RequestStatus.IN_PROGRAMMAZIONE
                    && r.getAssignmentStatus() == com.example.demo.requests.domain.AssignmentStatus.IN_ATTESA).count());
            model.addAttribute("acceptedAssignmentCount", assigned.stream().filter(r -> r.getStatus() == com.example.demo.requests.domain.RequestStatus.IN_PROGRAMMAZIONE
                    && r.getAssignmentStatus() == com.example.demo.requests.domain.AssignmentStatus.ACCETTATO).count());
            model.addAttribute("requestedCount", currentUser.isBanco() ? 0 : requestService.getRequestedByMe().size());
            List<ServiceRequest> attention = (currentUser.isBanco() ? visible : assigned).stream()
                    .filter(r -> currentUser.isBanco()
                            ? r.getStatus() == com.example.demo.requests.domain.RequestStatus.INVIATA
                                || (!r.getStatus().isFinal() && r.getAssignmentStatus() == com.example.demo.requests.domain.AssignmentStatus.RIFIUTATO)
                            : r.getStatus() == com.example.demo.requests.domain.RequestStatus.IN_PROGRAMMAZIONE
                                && r.getAssignmentStatus() == com.example.demo.requests.domain.AssignmentStatus.IN_ATTESA)
                    .limit(6).toList();
            var requesterNames = new java.util.HashMap<String, String>();
            var measureTitles = new java.util.HashMap<String, String>();
            for (ServiceRequest item : attention) {
                requesterNames.computeIfAbsent(item.getOptId(), code -> organizationApi.findById(code)
                        .map(OrganizationDto::name).orElse("Organizzazione non presente in anagrafica"));
                measureTitles.computeIfAbsent(item.getMeasureCode(), code -> catalogApi.findByCode(code)
                        .map(MeasureDto::title).orElse("Misura non presente in catalogo"));
            }
            model.addAttribute("attentionRequests", attention);
            model.addAttribute("homeRequesterNames", requesterNames);
            model.addAttribute("homeMeasureTitles", measureTitles);
        }
        return "requests/list";
    }

    private OptProfileView buildOptProfile(String optId, String optName) {
        List<String> supportedCodes = providersApi.findAllProviders().stream()
                .filter(p -> p.optId().equalsIgnoreCase(optId))
                .flatMap(p -> p.supportedMeasures().stream())
                .distinct()
                .toList();

        List<MeasureDto> accreditedMeasures = catalogApi.findActiveMeasures().stream()
                .filter(m -> supportedCodes.contains(m.code()))
                .toList();

        List<ServiceRequest> tasks = requestService.getAssignedToOptAsProvider(optId);

        return new OptProfileView(optId, optName, accreditedMeasures, tasks);
    }

    @PostMapping("/register-opt")
    public String registerOpt(@Valid @ModelAttribute("registerForm") RegisterOptForm form,
                              BindingResult bindingResult,
                              RedirectAttributes redirectAttributes) {
        CurrentUser currentUser = identityApi.getCurrentUser();
        if (!currentUser.isBanco()) {
            throw new AccessDeniedException("Operazione riservata esclusivamente al Banco.");
        }

        if (bindingResult.hasErrors()) {
            String errorMsg = bindingResult.getAllErrors().get(0).getDefaultMessage();
            redirectAttributes.addFlashAttribute("errorMessage", "Errore compilazione: " + errorMsg);
            return "redirect:/requests?section=organizations";
        }

        try {
            if ("OPERATORE".equalsIgnoreCase(form.getEntityType())) {
                optRegistrationService.registerNewIndependentOperator(
                        form.getOptId(),
                        form.getOptName(),
                        form.getUsername(),
                        form.getPassword(), form.toOffice()
                );
                redirectAttributes.addFlashAttribute("successMessage",
                        "Nuovo Operatore esterno registrato con successo: " + form.getOptName().trim() +
                        " (" + form.getOptId().trim().toUpperCase() + "). Utente '" +
                        form.getUsername().trim().toLowerCase() + "' attivo.");
            } else {
                optRegistrationService.registerNewOpt(
                        form.getOptId(),
                        form.getOptName(),
                        form.getUsername(),
                        form.getPassword(), form.toOffice()
                );
                redirectAttributes.addFlashAttribute("successMessage",
                        "Nuova OPT registrata con successo: " + form.getOptName().trim() +
                        " (" + form.getOptId().trim().toUpperCase() + "). Utente '" +
                        form.getUsername().trim().toLowerCase() + "' creato nel database.");
            }
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", "Errore durante la registrazione: " + e.getMessage());
        }

        return "redirect:/requests?section=organizations";
    }

    @PostMapping("/organizations/{organizationId}/office")
    public String updateOffice(@PathVariable String organizationId, @RequestParam String address,
            @RequestParam String city, @RequestParam String postcode, @RequestParam Double latitude,
            @RequestParam Double longitude, @RequestParam(defaultValue="false") boolean demo,
            RedirectAttributes feedback) {
        if (!identityApi.getCurrentUser().isBanco()) throw new AccessDeniedException("Operazione riservata al Banco.");
        try {
            locationService.updateOffice(organizationId, new com.example.demo.organizations.domain.OfficeLocation(
                    address, city, postcode, latitude, longitude, demo));
            feedback.addFlashAttribute("successMessage", "Sede aggiornata: " + organizationId + ". Le distanze sono state ricalcolate.");
        } catch (IllegalArgumentException e) { feedback.addFlashAttribute("errorMessage", e.getMessage()); }
        return "redirect:/requests?section=organizations&organization=" + java.net.URLEncoder.encode(organizationId, java.nio.charset.StandardCharsets.UTF_8);
    }

    @PostMapping("/my-measures")
    public String updateMyMeasures(@RequestParam(name = "supportedMeasures", required = false) List<String> supportedMeasures,
                                   RedirectAttributes redirectAttributes) {
        CurrentUser currentUser = identityApi.getCurrentUser();
        if (!currentUser.hasOptAccess()) {
            throw new AccessDeniedException("Operazione riservata alle organizzazioni e operatori (OPT).");
        }

        try {
            providersApi.updateOptMeasures(
                    currentUser.organizationId(),
                    supportedMeasures != null ? supportedMeasures : List.of()
            );
            String successMsg = currentUser.isOperatore()
                    ? "Competenze e servizi dell'operatore aggiornati con successo."
                    : "Misure e servizi svolti dalla tua organizzazione aggiornati con successo.";
            redirectAttributes.addFlashAttribute("successMessage", successMsg);
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", "Errore nell'aggiornamento competenze: " + e.getMessage());
        }
        return "redirect:/requests?section=services";
    }

    @PostMapping("/catalog/create")
    public String createMeasure(@RequestParam String code,
                                @RequestParam String title,
                                @RequestParam(required = false, defaultValue = "") String description,
                                @RequestParam(defaultValue = "false") boolean active,
                                @RequestParam(required=false) List<String> providerOptIds,
                                RedirectAttributes redirectAttributes) {
        CurrentUser currentUser = identityApi.getCurrentUser();
        if (!currentUser.isBanco()) {
            throw new AccessDeniedException("Operazione riservata esclusivamente al Banco.");
        }
        try {
            offeringAppointments.createMeasure(code,title,description,active,providerOptIds);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Nuova misura '" + code.trim().toUpperCase() + " - " + title.trim() + "' inserita con successo nel catalogo.");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:/requests?section=catalog";
    }

    @PostMapping("/catalog/edit")
    public String editMeasure(@RequestParam String code,
                              @RequestParam String title,
                              @RequestParam(required = false, defaultValue = "") String description,
                              @RequestParam(defaultValue = "false") boolean active,
                              RedirectAttributes redirectAttributes) {
        CurrentUser currentUser = identityApi.getCurrentUser();
        if (!currentUser.isBanco()) {
            throw new AccessDeniedException("Operazione riservata esclusivamente al Banco.");
        }
        try {
            catalogApi.updateMeasure(code, title, description, active);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Misura '" + code + "' modificata con successo.");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:/requests?section=catalog";
    }

    @PostMapping("/catalog/delete")
    public String deleteMeasure(@RequestParam String code,
                                RedirectAttributes redirectAttributes) {
        CurrentUser currentUser = identityApi.getCurrentUser();
        if (!currentUser.isBanco()) {
            throw new AccessDeniedException("Operazione riservata esclusivamente al Banco.");
        }
        try {
            if (requestService.isMeasureInUse(code)) {
                catalogApi.findByCode(code).ifPresent(m ->
                        catalogApi.updateMeasure(code, m.title(), m.description(), false)
                );
                redirectAttributes.addFlashAttribute("errorMessage",
                        "La misura '" + code + "' e associata a richieste nel sistema: e stata disattivata per preservare lo storico delle richieste.");
            } else {
                catalogApi.deleteMeasure(code);
                redirectAttributes.addFlashAttribute("successMessage",
                        "Misura '" + code + "' eliminata definitivamente dal catalogo.");
            }
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:/requests?section=catalog";
    }

    @GetMapping("/{id}")
    public String showRequestDetail(@PathVariable Long id, Model model, @RequestParam(required = false) Double radiusKm, @RequestParam(required = false) String panel) {
        ServiceRequest request = requestService.getRequestById(id);
        model.addAttribute("request", request);
        String selectedPanel = model.getAttribute("ticketPanel") instanceof String flashedPanel ? flashedPanel : panel;
        if (Boolean.TRUE.equals(model.getAttribute("appointmentModalOpen"))) selectedPanel = "appointment";
        if (Boolean.TRUE.equals(model.getAttribute("providerSelectionOpen")) || radiusKm != null) selectedPanel = "assignment";
        model.addAttribute("ticketPanel", selectedPanel != null && List.of("summary", "assignment", "appointment", "history", "actions").contains(selectedPanel) ? selectedPanel : "summary");
        organizationApi.findById(request.getOptId()).ifPresent(origin -> model.addAttribute("requesterOrganization",origin));
        if(identityApi.getCurrentUser().hasOptAccess()) model.addAttribute("requestTimeline",RequestTimelineStep.forRequester(request));
        model.addAttribute("assignmentExpanded", radiusKm != null);
        if(!model.containsAttribute("providerAvailabilityForm")) model.addAttribute("providerAvailabilityForm",new com.example.demo.appointments.web.AppointmentAvailabilityForm());
        // Saved reminders are private and never constrain or prefill the Banco appointment.
        var assignmentSettings = com.example.demo.appointments.domain.AppointmentSettings.defaults();
        model.addAttribute("assignmentAppointmentSettings",assignmentSettings);
        if (request.getAssignedProviderOptId() != null) {
            organizationApi.findById(request.getAssignedProviderOptId())
                    .ifPresent(recipient -> model.addAttribute("assignmentRecipient", recipient));
        }

        // Titolo testuale e dettagli della misura dal catalogo
        if (identityApi.getCurrentUser().isBanco()) {
            var workflow = BancoWorkflowView.from(request);
            model.addAttribute("bancoWorkflow",workflow);
            model.addAttribute("bancoCurrentStep",workflow.steps().stream().filter(step -> "current".equals(step.state())).findFirst().orElse(null));
            var declaredModes=request.getProviderAppointmentAvailability().getModes();
            boolean onlineAvailable=declaredModes.isEmpty() || declaredModes.contains(com.example.demo.appointments.domain.AppointmentMode.ONLINE);
            boolean inPersonAvailable=declaredModes.isEmpty() || declaredModes.contains(com.example.demo.appointments.domain.AppointmentMode.IN_SEDE);
            model.addAttribute("appointmentOnlineAvailable",onlineAvailable);
            model.addAttribute("appointmentInPersonAvailable",inPersonAvailable);
            model.addAttribute("appointmentMinDate",com.example.demo.appointments.domain.Appointment.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm")));
            if (!model.containsAttribute("appointmentForm")) {
                var form = new com.example.demo.appointments.web.AppointmentForm();
                form.setProviderOptId(request.getAssignedProviderOptId());
                var appointment = request.getAppointment();
                boolean preferOnline=onlineAvailable && request.getCommonAppointmentAvailability().getModes()
                        .equals(List.of(com.example.demo.appointments.domain.AppointmentMode.ONLINE));
                form.setMode(appointment != null ? appointment.getMode().name() : (preferOnline ? "ONLINE" : (inPersonAvailable ? "IN_SEDE" : (onlineAvailable ? "ONLINE" : ""))));
                form.setScheduledAt(appointment != null ? appointment.getScheduledAt().format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm")) : "");
                form.setInstructions(appointment != null ? appointment.getInstructions() : "");
                model.addAttribute("appointmentForm",form);
            }
        }
        catalogApi.findByCode(request.getMeasureCode()).ifPresent(measure ->
                model.addAttribute("measure", measure)
        );

        // Se l'utente è il Banco ed è in programmazione, mostra i provider idonei per quella misura (GRA-US3)
        identityApi.findCurrentUser().ifPresent(user -> {
            if (user.isBanco()) {
                var distanceOrigin = com.example.demo.geography.CampaniaMunicipalities.resolve(request.getOriginMunicipality()).orElse(null);
                model.addAttribute("distanceOrigin", distanceOrigin);
                var allNearby = locationService.searchFromMunicipality(request.getOriginMunicipality(), request.getMeasureCode(), null);
                var radiusProviderCounts = new java.util.LinkedHashMap<Integer, Long>();
                for (int radius : List.of(5, 10, 25, 50, 75)) {
                    radiusProviderCounts.put(radius, allNearby.stream()
                            .filter(provider -> provider.distanceKm() != null && provider.distanceKm() <= radius).count());
                }
                // Always count the full eligible set, even when the current view uses a smaller radius.
                model.addAttribute("radiusProviderCounts", radiusProviderCounts);
                var withinLimit = allNearby.stream()
                        .filter(provider -> provider.distanceKm() != null && provider.distanceKm() <= 75).toList();
                model.addAttribute("hasSearchableProviders", !allNearby.isEmpty());
                Double requestedRadius = radiusKm;
                List<com.example.demo.geography.NearbyProvider> nearby;
                try {
                    nearby = locationService.searchFromMunicipality(request.getOriginMunicipality(), request.getMeasureCode(), requestedRadius);
                    if (requestedRadius != null && nearby.isEmpty()) {
                        throw new IllegalArgumentException("Nessun erogatore compatibile entro " + requestedRadius + " km. Seleziona una distanza disponibile.");
                    }
                    model.addAttribute("radiusKm", requestedRadius);
                } catch (IllegalArgumentException e) {
                    model.addAttribute("locationError", e.getMessage());
                    nearby = distanceOrigin != null ? withinLimit : allNearby;
                    model.addAttribute("radiusKm", distanceOrigin != null ? 75.0 : null);
                }
                model.addAttribute("eligibleProviders", nearby);
                var history = new java.util.ArrayList<AssignmentHistoryView>();
                var names = new java.util.HashMap<String, String>();
                for (var event : request.getAssignmentHistory()) {
                    String name = names.computeIfAbsent(event.getProviderOptId(), code ->
                            organizationApi.findById(code).map(OrganizationDto::name).orElse("Erogatore non presente in anagrafica"));
                    history.add(new AssignmentHistoryView(event.getProviderOptId(), name, event.getAction(),
                            event.getNotes(), event.getOccurredAt()));
                }
                java.util.Collections.reverse(history);
                model.addAttribute("assignmentHistory", history);
                var recentHistory=new java.util.ArrayList<>(history.subList(0,Math.min(3,history.size())));
                java.util.Collections.reverse(recentHistory);
                var olderHistory=new java.util.ArrayList<>(history.subList(Math.min(3,history.size()),history.size()));
                java.util.Collections.reverse(olderHistory);
                model.addAttribute("recentAssignmentHistory",recentHistory);
                model.addAttribute("olderAssignmentHistory",olderHistory);
            }
        });

        return "requests/detail";
    }

    @GetMapping("/new")
    public String showCreateForm(Model model) {
        CurrentUser currentUser = identityApi.getCurrentUser();
        if (currentUser.isOperatore()) {
            throw new AccessDeniedException("Operazione non consentita: la figura dell'Operatore non può generare richieste.");
        }
        CreateRequestForm form = new CreateRequestForm();
        if (currentUser.isOpt()) {
            form.setOptId(currentUser.organizationId());
        }

        model.addAttribute("form", form);
        model.addAttribute("measures", catalogApi.findActiveMeasures());
        model.addAttribute("organizations", organizationApi.findAllOrganizations());
        return "requests/create";
    }

    @PostMapping
    public String createRequest(@Valid @ModelAttribute("form") CreateRequestForm form,
                                BindingResult bindingResult,
                                Model model,
                                RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            model.addAttribute("measures", catalogApi.findActiveMeasures());
            model.addAttribute("organizations", organizationApi.findAllOrganizations());
            return "requests/create";
        }

        try {
            var preferences=form.toAvailability();
            ServiceRequest created = requestService.createRequest(form.getOptId(),form.getMeasureCode(),form.getDescription(),
                    form.getBeneficiaryType(),form.getPeopleCount(),form.getOriginMunicipality(),preferences,
                    form.getAssistedPhone(),form.getAssistedEmail());
            redirectAttributes.addFlashAttribute("successMessage",
                    "Richiesta inviata con successo al Banco. Codice: " + created.getDisplayCode());
            return "redirect:/requests/" + created.getId();
        } catch (Exception e) {
            log.error("Invio richiesta non riuscito", e);
            model.addAttribute("errorMessage", e instanceof IllegalArgumentException
                    ? e.getMessage()
                    : "Salvataggio non riuscito. Controlla l'elenco delle richieste prima di riprovare l'invio. Se il problema si ripete, contatta il Banco.");
            if (!(e instanceof IllegalArgumentException)) {
                redirectAttributes.addFlashAttribute("errorMessage", model.getAttribute("errorMessage"));
                return "redirect:/requests";
            }
            model.addAttribute("measures", catalogApi.findActiveMeasures());
            model.addAttribute("organizations", organizationApi.findAllOrganizations());
            return "requests/create";
        }
    }

    @PostMapping("/{id}/start-review")
    public String startReview(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        try {
            requestService.startReview(id);
            redirectAttributes.addFlashAttribute("successMessage", "Richiesta presa in carico dal Banco.");
        } catch (AccessDeniedException e) {
            redirectAttributes.addFlashAttribute("errorMessage", "Permesso negato: " + e.getMessage());
        } catch (InvalidStateTransitionException | IllegalArgumentException e) {
            redirectAttributes.addFlashAttribute("errorMessage", "Transizione bloccata: " + e.getMessage());
        }
        redirectAttributes.addFlashAttribute("ticketPanel", "assignment");
        return "redirect:/requests/" + id;
    }

    @PostMapping("/{id}/assign-provider")
    public String assignProvider(@PathVariable Long id,
                                 @RequestParam String providerOptId,
                                 @RequestParam(required = false) String reason,
                                 RedirectAttributes redirectAttributes) {
        try {
            requestService.assignProvider(id, providerOptId, reason);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Ticket aggiornato");
        } catch (AccessDeniedException e) {
            redirectAttributes.addFlashAttribute("errorMessage", "Permesso negato: " + e.getMessage());
            redirectAttributes.addFlashAttribute("providerSelectionOpen",true);
            redirectAttributes.addFlashAttribute("selectedProviderOptId",providerOptId);
            redirectAttributes.addFlashAttribute("providerChangeReason",reason);
        } catch (InvalidStateTransitionException | IllegalArgumentException e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
            redirectAttributes.addFlashAttribute("providerSelectionOpen",true);
            redirectAttributes.addFlashAttribute("selectedProviderOptId",providerOptId);
            redirectAttributes.addFlashAttribute("providerChangeReason",reason);
        }
        redirectAttributes.addFlashAttribute("ticketPanel", "assignment");
        return "redirect:/requests/" + id;
    }

    @PostMapping("/{id}/revoke-assignment")
    public String revokeAssignment(@PathVariable Long id, @RequestParam String reason, RedirectAttributes feedback) {
        try {
            requestService.revokeAssignment(id, reason);
            feedback.addFlashAttribute("successMessage", "Incarico revocato. Il ticket resta aperto con lo stesso codice: scegli il nuovo erogatore.");
        } catch (AccessDeniedException | InvalidStateTransitionException | IllegalArgumentException e) {
            feedback.addFlashAttribute("errorMessage", e.getMessage());
        }
        feedback.addFlashAttribute("ticketPanel", "assignment");
        return "redirect:/requests/" + id;
    }

    @PostMapping("/{id}/accept-assignment")
    public String acceptAssignment(@PathVariable Long id,
            @ModelAttribute("providerAvailabilityForm") com.example.demo.appointments.web.AppointmentAvailabilityForm availabilityForm,
            RedirectAttributes feedback) {
        try {
            requestService.acceptAssignment(id,availabilityForm.toAvailability());
            feedback.addFlashAttribute("successMessage", "Incarico accettato. Le disponibilità sono visibili al Banco per fissare l'appuntamento.");
        } catch (AccessDeniedException | InvalidStateTransitionException | IllegalArgumentException e) {
            feedback.addFlashAttribute("errorMessage", e.getMessage());
            feedback.addFlashAttribute("providerAvailabilityForm",availabilityForm);
        }
        return "redirect:/requests/" + id;
    }

    @PostMapping("/{id}/decline-assignment")
    public String declineAssignment(@PathVariable Long id, @RequestParam String reason, RedirectAttributes feedback) {
        try {
            requestService.declineAssignment(id, reason);
            feedback.addFlashAttribute("successMessage", "Incarico rifiutato. Il Banco potrà assegnarlo a un altro erogatore.");
        } catch (AccessDeniedException | InvalidStateTransitionException | IllegalArgumentException e) {
            feedback.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:/requests/" + id;
    }

    @PostMapping("/{id}/complete")
    public String complete(@PathVariable Long id,
                           @RequestParam(required = false, defaultValue = "Servizio erogato con successo tramite l'OPT incaricata") String outcomeNotes,
                           RedirectAttributes redirectAttributes) {
        try {
            requestService.complete(id, outcomeNotes);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Pratica chiusa definitivamente. Assegnazione e appuntamento non sono più modificabili.");
        } catch (AccessDeniedException e) {
            redirectAttributes.addFlashAttribute("errorMessage", "Permesso negato: " + e.getMessage());
        } catch (InvalidStateTransitionException | IllegalArgumentException e) {
            redirectAttributes.addFlashAttribute("errorMessage", "Transizione bloccata: " + e.getMessage());
        }
        redirectAttributes.addFlashAttribute("ticketPanel", "history");
        return "redirect:/requests/" + id;
    }

    @PostMapping("/{id}/cancel")
    public String cancel(@PathVariable Long id,
                         @RequestParam(required = false, defaultValue = "Annullata per rinuncia o cambio esigenze") String reason,
                         RedirectAttributes redirectAttributes) {
        try {
            requestService.cancel(id, reason);
            redirectAttributes.addFlashAttribute("successMessage", "Richiesta annullata.");
        } catch (AccessDeniedException e) {
            redirectAttributes.addFlashAttribute("errorMessage", "Permesso negato: " + e.getMessage());
        } catch (InvalidStateTransitionException | IllegalArgumentException e) {
            redirectAttributes.addFlashAttribute("errorMessage", "Transizione bloccata: " + e.getMessage());
        }
        return "redirect:/requests/" + id;
    }

    @PostMapping("/{id}/reject")
    public String reject(@PathVariable Long id,
                         @RequestParam(required = false, defaultValue = "Nessun erogatore disponibile o criteri non soddisfatti") String reason,
                         RedirectAttributes redirectAttributes) {
        redirectAttributes.addFlashAttribute("ticketPanel", "actions");
        try {
            requestService.reject(id, reason);
            redirectAttributes.addFlashAttribute("ticketPanel", "history");
            redirectAttributes.addFlashAttribute("successMessage", "Richiesta rifiutata dal Banco.");
        } catch (AccessDeniedException e) {
            redirectAttributes.addFlashAttribute("errorMessage", "Permesso negato: " + e.getMessage());
        } catch (InvalidStateTransitionException | IllegalArgumentException e) {
            redirectAttributes.addFlashAttribute("errorMessage", "Transizione bloccata: " + e.getMessage());
        }
        return "redirect:/requests/" + id;
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        try {
            requestService.deleteRequest(id);
            redirectAttributes.addFlashAttribute("successMessage", "Richiesta eliminata definitivamente dal database.");
        } catch (AccessDeniedException e) {
            redirectAttributes.addFlashAttribute("errorMessage", "Permesso negato: " + e.getMessage());
            return "redirect:/requests/" + id;
        } catch (RequestNotFoundException e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:/requests";
    }

    @ExceptionHandler(AccessDeniedException.class)
    public String handleAccessDenied(AccessDeniedException ex, RedirectAttributes redirectAttributes) {
        redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        return "redirect:/requests";
    }

    @ExceptionHandler(RequestNotFoundException.class)
    public String handleNotFound(RequestNotFoundException ex, RedirectAttributes redirectAttributes) {
        redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        return "redirect:/requests";
    }
}
