package com.example.demo.appointments.domain;

import jakarta.persistence.*;
import java.net.URI;

/** Defaults for one provider/measure pair; each appointment keeps its own snapshot. */
@Embeddable
public class AppointmentSettings {
    private boolean onlineAvailable;
    private boolean inPersonAvailable;
    @Column(length=120) private String platform;
    @Column(length=1000) private String meetingUrl;
    @Column(length=500) private String address;

    protected AppointmentSettings() {}
    public AppointmentSettings(boolean onlineAvailable, boolean inPersonAvailable,
                               String platform, String meetingUrl, String address) {
        if (!onlineAvailable && !inPersonAvailable)
            throw new IllegalArgumentException("Seleziona almeno una modalità di appuntamento.");
        this.onlineAvailable = onlineAvailable;
        this.inPersonAvailable = inPersonAvailable;
        this.platform = onlineAvailable ? text(platform,120,"La piattaforma") : null;
        this.meetingUrl = onlineAvailable ? webLink(meetingUrl) : null;
        this.address = inPersonAvailable ? text(address,500,"L'indirizzo") : null;
    }
    public static AppointmentSettings defaults() { return new AppointmentSettings(true,true,null,null,null); }
    public static String text(String value, int max, String label) {
        if (value == null || value.isBlank()) return null;
        if (value.strip().length() > max) throw new IllegalArgumentException(label+" può contenere al massimo "+max+" caratteri.");
        return value.strip();
    }
    public static String webLink(String value) {
        String link = text(value,1000,"Il link");
        if (link == null) return null;
        try {
            URI uri = URI.create(link);
            if (!("https".equalsIgnoreCase(uri.getScheme()) || "http".equalsIgnoreCase(uri.getScheme()))
                    || uri.getHost() == null || uri.getUserInfo() != null) throw new IllegalArgumentException();
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Inserisci un link valido che inizi con https:// oppure http://.");
        }
        return link;
    }
    public boolean isOnlineAvailable() { return onlineAvailable; }
    public boolean isInPersonAvailable() { return inPersonAvailable; }
    public String getPlatform() { return platform; }
    public String getMeetingUrl() { return meetingUrl; }
    public String getAddress() { return address; }
}
