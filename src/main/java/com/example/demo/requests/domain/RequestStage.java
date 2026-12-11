package com.example.demo.requests.domain;

/** Shared operational stage, derived from the persisted request and its active appointment. */
public enum RequestStage {
    INVIATA("Inviata", "badge-status-inviata"),
    IN_PROGRAMMAZIONE("In programmazione", "badge-status-programmazione"),
    APPUNTAMENTO_CONFERMATO("Appuntamento confermato", "badge-status-appuntamento"),
    COMPLETATA("Completata", "badge-status-completata"),
    ANNULLATA("Annullata", "badge-status-annullata"),
    RIFIUTATA("Rifiutata", "badge-status-rifiutata");

    private final String label;
    private final String badgeClass;
    RequestStage(String label, String badgeClass) { this.label=label; this.badgeClass=badgeClass; }
    public String getLabel() { return label; }
    public String getBadgeClass() { return badgeClass; }
}
