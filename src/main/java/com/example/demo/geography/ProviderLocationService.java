package com.example.demo.geography;

import com.example.demo.organizations.api.*;
import com.example.demo.organizations.domain.OfficeLocation;
import com.example.demo.organizations.infrastructure.OrganizationRepository;
import com.example.demo.providers.api.ProvidersApi;
import com.example.demo.identity.api.IdentityApi;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.access.AccessDeniedException;
import java.util.*;

@Service
public class ProviderLocationService {
    private final OrganizationApi organizations;
    private final ProvidersApi providers;
    private final OrganizationRepository repository;
    private final IdentityApi identity;
    public ProviderLocationService(OrganizationApi organizations, ProvidersApi providers, OrganizationRepository repository, IdentityApi identity) {
        this.organizations=organizations; this.providers=providers; this.repository=repository; this.identity=identity;
    }
    public List<NearbyProvider> search(String requesterId, String measureCode, Double radiusKm) {
        OfficeLocation origin = organizations.findById(requesterId).map(OrganizationDto::office).orElse(null);
        return searchFromCoordinates(measureCode, radiusKm,
                origin != null && origin.isLocated() ? origin.getLatitude() : null,
                origin != null && origin.isLocated() ? origin.getLongitude() : null,
                "La sede richiedente non è localizzata: configura l'indirizzo prima di filtrare per distanza.");
    }

    public List<NearbyProvider> searchFromMunicipality(String municipality, String measureCode, Double radiusKm) {
        var origin = CampaniaMunicipalities.resolve(municipality).orElse(null);
        return searchFromCoordinates(measureCode, radiusKm,
                origin != null ? origin.latitude() : null, origin != null ? origin.longitude() : null,
                "Comune dell'assistito non localizzato: indica un comune valido della Campania nella richiesta per calcolare le distanze.");
    }

    private List<NearbyProvider> searchFromCoordinates(String measureCode, Double radiusKm,
            Double latitude, Double longitude, String missingOriginMessage) {
        if (radiusKm != null && (!Double.isFinite(radiusKm) || radiusKm < 0 || radiusKm > 75))
            throw new IllegalArgumentException("Il raggio deve essere compreso tra 0 e 75 km.");
        if (radiusKm != null && (latitude == null || longitude == null))
            throw new IllegalArgumentException(missingOriginMessage);
        var offices = new HashMap<String, OfficeLocation>();
        for (var org : organizations.findAllOrganizations()) offices.put(org.id(), org.office());
        return providers.findByMeasure(measureCode).stream().map(provider -> {
            OfficeLocation target = offices.get(provider.optId());
            Double distance = latitude != null && longitude != null && target != null && target.isLocated()
                    ? CampaniaGeography.distanceKm(latitude, longitude, target.getLatitude(), target.getLongitude()) : null;
            return new NearbyProvider(provider.name(), provider.optId(), target, distance);
        }).filter(p -> p.office() == null || p.office().isLocated())
          .filter(p -> radiusKm == null || (p.distanceKm() != null && p.distanceKm() <= radiusKm))
          .sorted(Comparator.comparing(NearbyProvider::distanceKm, Comparator.nullsLast(Double::compareTo))
                  .thenComparing(NearbyProvider::name, String.CASE_INSENSITIVE_ORDER).thenComparing(NearbyProvider::optId)).toList();
    }
    @Transactional
    public void updateOffice(String organizationId, OfficeLocation office) {
        if (!identity.getCurrentUser().isBanco()) throw new AccessDeniedException("Solo il Banco può modificare le sedi della rete.");
        var org = repository.findById(organizationId).orElseThrow(() -> new IllegalArgumentException("Organizzazione non trovata."));
        if (!List.of("OPT", "OPERATORE").contains(org.getType())) throw new IllegalArgumentException("Seleziona una OPT o un operatore.");
        org.updateOffice(office);
        repository.save(org);
    }
}
