package com.example.demo.organizations.domain;

import jakarta.persistence.*;
import com.example.demo.geography.CampaniaGeography;

@Embeddable
public class OfficeLocation {
    @Column(name="office_address", length=250) private String address;
    @Column(name="office_city", length=100) private String city;
    @Column(name="office_postcode", length=5) private String postcode;
    @Column(name="office_latitude") private Double latitude;
    @Column(name="office_longitude") private Double longitude;
    @Column(name="office_demo") private Boolean demo;

    protected OfficeLocation() {}
    public OfficeLocation(String address, String city, String postcode, Double latitude, Double longitude, boolean demo) {
        if (address == null || address.isBlank() || address.trim().length() > 250
                || city == null || city.isBlank() || city.trim().length() > 100)
            throw new IllegalArgumentException("Indica indirizzo (massimo 250 caratteri) e comune (massimo 100).");
        if (postcode == null || !postcode.matches("\\d{5}"))
            throw new IllegalArgumentException("Il CAP deve contenere cinque cifre.");
        if ((latitude != null || longitude != null) && !CampaniaGeography.contains(latitude, longitude))
            throw new IllegalArgumentException("Seleziona una sede all'interno della Campania, con entrambe le coordinate valide.");
        this.address=address.trim(); this.city=city.trim(); this.postcode=postcode;
        this.latitude=latitude; this.longitude=longitude; this.demo=demo;
    }
    public String getAddress() { return address; }
    public String getCity() { return city; }
    public String getPostcode() { return postcode; }
    public Double getLatitude() { return latitude; }
    public Double getLongitude() { return longitude; }
    public boolean isDemo() { return Boolean.TRUE.equals(demo); }
    public boolean isLocated() { return CampaniaGeography.contains(latitude, longitude); }
}
