package com.example.demo.appointments.application;

import com.example.demo.appointments.domain.AppointmentSettings;
import com.example.demo.catalog.api.CatalogApi;
import com.example.demo.identity.api.IdentityApi;
import com.example.demo.organizations.api.OrganizationApi;
import com.example.demo.providers.api.ProvidersApi;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;

@Service
@Transactional
public class OfferingAppointmentService {
    private final ProvidersApi providers;
    private final CatalogApi catalog;
    private final OrganizationApi organizations;
    private final IdentityApi identity;
    public OfferingAppointmentService(ProvidersApi providers, CatalogApi catalog, OrganizationApi organizations, IdentityApi identity) {
        this.providers=providers; this.catalog=catalog; this.organizations=organizations; this.identity=identity;
    }
    /** Private reminders: only the provider organization can read or change them. */
    public void save(String organizationId, String measureCode, AppointmentSettings settings) {
        var user=identity.getCurrentUser();
        if (!user.hasOptAccess() || !organizationId.equalsIgnoreCase(user.organizationId()))
            throw new AccessDeniedException("Puoi salvare solo i promemoria della tua organizzazione.");
        requireProvider(organizationId);
        if (catalog.findByCode(measureCode).isEmpty()) throw new IllegalArgumentException("Misura non trovata.");
        if (providers.findByMeasure(measureCode).stream().noneMatch(p -> p.optId().equalsIgnoreCase(organizationId)))
            throw new IllegalArgumentException("Il servizio non è offerto dalla tua organizzazione.");
        providers.updateAppointmentSettings(organizationId,measureCode,settings);
    }
    public void createMeasure(String code, String title, String description, boolean active,
                              List<String> organizationIds) {
        if (!identity.getCurrentUser().isBanco()) throw new AccessDeniedException("Operazione riservata al Banco.");
        var ids=organizationIds == null ? List.<String>of() : organizationIds.stream().distinct().toList();
        ids.forEach(this::requireProvider);
        catalog.createMeasure(code,title,description,active);
        for (String id:ids) associate(id,code.strip().toUpperCase(Locale.ROOT));
    }
    public void associate(String id, String code) {
        if (!identity.getCurrentUser().isBanco()) throw new AccessDeniedException("Operazione riservata al Banco.");
        requireProvider(id);
        if (catalog.findByCode(code).isEmpty()) throw new IllegalArgumentException("Misura non trovata.");
        var measures=new LinkedHashSet<String>();
        providers.findAllProviders().stream().filter(p->p.optId().equalsIgnoreCase(id)).forEach(p->measures.addAll(p.supportedMeasures()));
        measures.add(code);
        providers.updateOptMeasures(id,List.copyOf(measures));
    }
    private void requireProvider(String id) {
        var org=organizations.findById(id).orElseThrow(() -> new IllegalArgumentException("Organizzazione non trovata."));
        if (!List.of("OPT","OPERATORE").contains(org.type())) throw new IllegalArgumentException("Seleziona una OPT o un operatore.");
    }
}
