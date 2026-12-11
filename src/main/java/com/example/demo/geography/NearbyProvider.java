package com.example.demo.geography;

import com.example.demo.organizations.domain.OfficeLocation;
import java.util.Locale;

public record NearbyProvider(String name, String optId, OfficeLocation office, Double distanceKm) {
    public boolean located() { return office != null && office.isLocated(); }
    public String distanceLabel() {
        if (distanceKm == null) return "Distanza non disponibile";
        if (distanceKm > 0 && distanceKm < 0.1) return "< 0,1 km";
        return String.format(Locale.ITALY, "%.1f km", distanceKm);
    }
}
