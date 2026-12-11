package com.example.demo.requests.domain;

public enum RequestStatus {
    INVIATA("Inviata"),
    IN_PROGRAMMAZIONE("In programmazione"),
    COMPLETATA("Completata"),
    ANNULLATA("Annullata"),
    RIFIUTATA("Rifiutata");

    private final String label;

    RequestStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    public boolean isFinal() {
        return this == COMPLETATA || this == ANNULLATA || this == RIFIUTATA;
    }
}
