package com.example.demo.identity.api;

public record CurrentUser(String username, UserRole role, String organizationId) {

    public boolean isBanco() {
        return role == UserRole.BANCO;
    }

    public boolean isOpt() {
        return role == UserRole.OPT;
    }

    public boolean isOperatore() {
        return role == UserRole.OPERATORE;
    }

    public boolean banco() {
        return isBanco();
    }

    public boolean opt() {
        return isOpt();
    }

    public boolean operatore() {
        return isOperatore();
    }

    /**
     * Ritorna true se l'utente ha accesso operativo (sia ente con ruolo OPT che semplice Operatore P.IVA).
     */
    public boolean hasOptAccess() {
        return role == UserRole.OPT || role == UserRole.OPERATORE;
    }
}
