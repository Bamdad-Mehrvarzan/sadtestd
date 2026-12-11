package com.example.demo.requests.web;

import com.example.demo.catalog.api.MeasureDto;
import com.example.demo.requests.domain.ServiceRequest;

import java.util.List;

/**
 * Vista di riepilogo per una singola organizzazione (OPT).
 * L'OPT è una struttura unica (es. Caritas) che offre servizi mediante i propri operatori.
 */
public record OptProfileView(
        String optId,
        String optName,
        List<MeasureDto> accreditedMeasures,
        List<ServiceRequest> assignedTasks
) {
}
