package com.example.demo.requests.web;

import com.example.demo.requests.domain.*;
import java.util.*;

/** Presentation of the Banco workflow; actions still use the existing protected endpoints. */
public record BancoWorkflowView(String state, List<Step> steps) {
    public record Step(int number, String label, String state) {}
    public static BancoWorkflowView from(ServiceRequest request) {
        String state;
        int current;
        if(request.getStatus().isFinal()) {
            state=request.getStatus().name();
            current=request.getStatus()==RequestStatus.COMPLETATA ? 5 : -1;
        } else if(request.getStatus()==RequestStatus.INVIATA) { state="INVIATA";current=0; }
        else if(request.getAssignmentStatus()==AssignmentStatus.RIFIUTATO) { state="DA_RIASSEGNARE";current=1; }
        else if(request.getAssignedProviderOptId()==null) { state="DA_ASSEGNARE";current=1; }
        else if(request.getAssignmentStatus()==AssignmentStatus.IN_ATTESA) { state="IN_ATTESA";current=2; }
        else if(request.getStage()==RequestStage.APPUNTAMENTO_CONFERMATO) { state="APPUNTAMENTO_CONFERMATO";current=4; }
        else { state="ACCETTATO";current=3; }
        String[] labels={"Presa in carico","Assegnazione","Accettazione","Appuntamento","Completamento"};
        var steps=new ArrayList<Step>();
        for(int i=0;i<labels.length;i++) steps.add(new Step(i+1,labels[i],i<current ? "done" : i==current ? "current" : "upcoming"));
        return new BancoWorkflowView(state,List.copyOf(steps));
    }
}
