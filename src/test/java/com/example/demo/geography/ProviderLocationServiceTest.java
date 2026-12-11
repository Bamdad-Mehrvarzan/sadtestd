package com.example.demo.geography;

import org.junit.jupiter.api.Test;
import com.example.demo.organizations.api.*;
import com.example.demo.providers.api.*;
import com.example.demo.organizations.domain.OfficeLocation;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.util.*;

class ProviderLocationServiceTest {
    private final OrganizationApi organizations=mock(OrganizationApi.class);
    private final ProvidersApi providers=mock(ProvidersApi.class);
    private final ProviderLocationService service=new ProviderLocationService(organizations,providers,null,null);
    private void fixture(boolean missingOrigin) {
        var origin=new OrganizationDto("RICHIEDENTE","OPT origine","OPT",missingOrigin?null:DemoOffices.forOrganization("OPT-1"));
        var near=new OrganizationDto("VICINO","Operatore vicino","OPERATORE",DemoOffices.forOrganization("OPT-3")); // Caserta
        var far=new OrganizationDto("LONTANO","OPT lontana","OPT",DemoOffices.forOrganization("OPT-2")); // Salerno
        when(organizations.findById("RICHIEDENTE")).thenReturn(Optional.of(origin));
        when(organizations.findAllOrganizations()).thenReturn(List.of(origin,near,far));
        when(providers.findByMeasure("MIS-01")).thenReturn(List.of(
            new ProviderDto("F","OPT lontana","LONTANO",List.of("MIS-01")),
            new ProviderDto("U","Sede sconosciuta","SCONOSCIUTO",List.of("MIS-01")),
            new ProviderDto("N","Operatore vicino","VICINO",List.of("MIS-01"))));
    }
    @Test void sortsFromRequesterIncludingOperatorsAndPlacesUnknownsLast() {
        fixture(false); var result=service.search("RICHIEDENTE","MIS-01",null);
        assertEquals(List.of("VICINO","LONTANO","SCONOSCIUTO"),result.stream().map(NearbyProvider::optId).toList());
        assertNull(result.getLast().distanceKm()); assertEquals("Distanza non disponibile",result.getLast().distanceLabel());
        verify(providers).findByMeasure("MIS-01");
    }
    @Test void radiusFiltersUsingFullPrecisionAndKeepsOriginUnchanged() {
        fixture(false);
        assertEquals(List.of("VICINO"),service.search("RICHIEDENTE","MIS-01",30.0).stream().map(NearbyProvider::optId).toList());
        assertTrue(service.search("RICHIEDENTE","MIS-01",0.0).isEmpty());
        for(double invalid:new double[]{-1,75.01,76,501,Double.NaN,Double.POSITIVE_INFINITY})
            assertThrows(IllegalArgumentException.class,()->service.search("RICHIEDENTE","MIS-01",invalid));
    }
    @Test void municipalityOriginDoesNotDependOnRequesterOffice() {
        fixture(true);
        var result=service.searchFromMunicipality("  aversa (ce)  ","MIS-01",25.0);
        assertEquals(List.of("VICINO"),result.stream().map(NearbyProvider::optId).toList());
        assertEquals(CampaniaGeography.distanceKm(40.9731,14.2061,41.0744,14.3325),result.getFirst().distanceKm(),0.000001);
        verify(organizations,never()).findById(anyString());
        assertTrue(service.searchFromMunicipality("Roma","MIS-01",null).stream().allMatch(p->p.distanceKm()==null));
        assertThrows(IllegalArgumentException.class,()->service.searchFromMunicipality(null,"MIS-01",10.0));
        assertEquals(CampaniaMunicipalities.resolve("Aversa"),CampaniaMunicipalities.resolve("AVERSA (CE)"));
        assertEquals(CampaniaMunicipalities.resolve("Sant’Antimo"),CampaniaMunicipalities.resolve("Sant'Antimo"));
        assertTrue(CampaniaMunicipalities.resolve("Aversa (NA)").isEmpty());
    }
    @Test void missingOriginShowsNoFabricatedZeroAndCannotFilterByDistance() {
        fixture(true); assertTrue(service.search("RICHIEDENTE","MIS-01",null).stream().allMatch(p->p.distanceKm()==null));
        assertThrows(IllegalArgumentException.class,()->service.search("RICHIEDENTE","MIS-01",30.0));
    }
}
