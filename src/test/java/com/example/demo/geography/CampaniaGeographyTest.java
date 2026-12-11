package com.example.demo.geography;

import org.junit.jupiter.api.Test;
import com.example.demo.organizations.domain.OfficeLocation;
import static org.junit.jupiter.api.Assertions.*;

class CampaniaGeographyTest {
    @Test void boundaryIncludesCampaniaAndItsIslandsButExcludesNeighbouringRegionsAndSea() {
        assertTrue(CampaniaGeography.contains(40.8518,14.2681)); // Napoli
        assertTrue(CampaniaGeography.contains(41.1298,14.7826)); // Benevento
        assertTrue(CampaniaGeography.contains(40.9144,14.7906)); // Avellino
        assertTrue(CampaniaGeography.contains(40.55,14.24)); // Capri
        assertFalse(CampaniaGeography.contains(41.9028,12.4964)); // Roma
        assertFalse(CampaniaGeography.contains(41.4676,12.9037)); // Latina, inside coarse bounding rectangle
        assertFalse(CampaniaGeography.contains(40.64,15.805)); // Potenza, inside coarse bounding rectangle
        assertFalse(CampaniaGeography.contains(40.5,14.0)); // mare
    }
    @Test void invalidOrMissingCoordinatesNeverBecomeARealLocation() {
        assertFalse(CampaniaGeography.contains(null,14.2));
        assertFalse(CampaniaGeography.contains(Double.NaN,14.2));
        assertFalse(CampaniaGeography.contains(40.8,Double.POSITIVE_INFINITY));
        assertThrows(IllegalArgumentException.class,()->new OfficeLocation("Sede","Roma","00100",41.9028,12.4964,false));
        assertThrows(IllegalArgumentException.class,()->new OfficeLocation("Sede","Napoli","80142",40.8518,null,false));
        assertThrows(IllegalArgumentException.class,()->new OfficeLocation("Sede","Napoli","ABC",40.8518,14.2681,false));
    }
    @Test void haversineHasKnownDistanceSymmetryAndZero() {
        double distance=CampaniaGeography.distanceKm(40.8518,14.2681,40.6824,14.7681);
        assertEquals(46.15,distance,0.2); // Napoli–Salerno, straight-line
        assertEquals(distance,CampaniaGeography.distanceKm(40.6824,14.7681,40.8518,14.2681),1e-9);
        assertEquals(0,CampaniaGeography.distanceKm(40.8518,14.2681,40.8518,14.2681));
    }
    @Test void everyDemoTownIsInsideCampaniaAndAssignmentIsStable() {
        for(int i=1;i<=25;i++) {
            var a=DemoOffices.forOrganization("OPT-"+i);
            assertTrue(a.isLocated(), a.getCity()); assertTrue(a.isDemo());
            assertEquals(a.getLatitude(),DemoOffices.forOrganization("OPT-"+i).getLatitude());
        }
        assertTrue(DemoOffices.forOrganization("OP-NOME").isLocated());
    }
}
