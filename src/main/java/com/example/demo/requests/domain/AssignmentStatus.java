package com.example.demo.requests.domain;

public enum AssignmentStatus {
    NON_ASSEGNATO("Da assegnare"),
    IN_ATTESA("In attesa di accettazione"),
    ACCETTATO("Incarico accettato"),
    RIFIUTATO("Incarico rifiutato — da riassegnare");

    private final String label;
    AssignmentStatus(String label) { this.label = label; }
    public String getLabel() { return label; }
}
