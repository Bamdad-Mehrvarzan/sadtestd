package com.example.demo.requests.domain;

import jakarta.persistence.*;

/** Recapiti separati dalle note, utilizzati per comunicare l'appuntamento. */
@Embeddable
public class AssistedContact {
    public static final String PHONE_PATTERN="^[+]?([0-9 ()/.-]){7,39}$";
    @Column(name="assisted_phone",length=40) private String phone;
    @Column(name="assisted_email",length=254) private String email;
    protected AssistedContact() {}
    public AssistedContact(String phone,String email){
        this.phone=clean(phone);this.email=clean(email);
        if(this.phone==null && this.email==null) throw new IllegalArgumentException("Inserisci almeno un recapito dell’assistito: telefono oppure email.");
        if(this.phone!=null){
            long digits=this.phone.chars().filter(Character::isDigit).count();
            if(!this.phone.matches(PHONE_PATTERN) || digits<7 || digits>15) throw new IllegalArgumentException("Inserisci un numero di telefono valido, con 7–15 cifre ed eventuale prefisso internazionale.");
        }
        if(this.email!=null && (this.email.length()>254 || !this.email.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$"))) throw new IllegalArgumentException("Inserisci un indirizzo email valido.");
    }
    public static String clean(String value){return value==null || value.isBlank()?null:value.strip();}
    public String getPhone(){return phone;}
    public String getEmail(){return email;}
}
