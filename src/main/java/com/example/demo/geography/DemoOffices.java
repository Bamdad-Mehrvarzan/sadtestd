package com.example.demo.geography;

import com.example.demo.organizations.domain.OfficeLocation;

/** Fictitious offices at conventional town-centre points, never actual organizational addresses. */
public final class DemoOffices {
    private DemoOffices() {}
    private record Town(String city, String postcode, double lat, double lon) {}
    private static final Town[] TOWNS = {
        new Town("Napoli", "80100", 40.8518, 14.2681),
        new Town("Salerno", "84121", 40.6824, 14.7681),
        new Town("Caserta", "81100", 41.0744, 14.3325),
        new Town("Benevento", "82100", 41.1298, 14.7826),
        new Town("Avellino", "83100", 40.9144, 14.7906),
        new Town("Pozzuoli", "80078", 40.8231, 14.1222),
        new Town("Nola", "80035", 40.9261, 14.5278),
        new Town("Battipaglia", "84091", 40.6086, 14.9822),
        new Town("Ariano Irpino", "83031", 41.1539, 15.0889),
        new Town("Aversa", "81031", 40.9731, 14.2075)
    };
    public static OfficeLocation forOrganization(String id) {
        // Stable distribution: original organizations and later registrations keep their names and codes.
        String digits = id.replaceAll("[^0-9]", "");
        int index = digits.isEmpty() ? Math.floorMod(id.hashCode(), TOWNS.length)
                : new java.math.BigInteger(digits).subtract(java.math.BigInteger.ONE).mod(java.math.BigInteger.valueOf(TOWNS.length)).intValue();
        var town = TOWNS[index];
        return new OfficeLocation("Sede demo — punto convenzionale nel centro di " + town.city(),
                town.city(), town.postcode(), town.lat(), town.lon(), true);
    }
}
