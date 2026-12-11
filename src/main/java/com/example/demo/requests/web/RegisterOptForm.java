package com.example.demo.requests.web;

import jakarta.validation.constraints.NotBlank;

public class RegisterOptForm {

    private String entityType = "OPT"; // "OPT" oppure "OPERATORE"

    private String optId;

    private String optName;

    @NotBlank(message = "Lo username è obbligatorio")
    private String username;

    @NotBlank(message = "La password è obbligatoria")
    private String password;

    private String address;
    public String getAddress() { return address; }
    public void setAddress(String value) { this.address=value; }
    private String city;
    public String getCity() { return city; }
    public void setCity(String value) { this.city=value; }
    private String postcode;
    public String getPostcode() { return postcode; }
    public void setPostcode(String value) { this.postcode=value; }
    private boolean demo;
    public boolean isDemo() { return demo; }
    public void setDemo(boolean value) { demo=value; }
    public com.example.demo.organizations.domain.OfficeLocation toOffice() {
        return new com.example.demo.organizations.domain.OfficeLocation(address,city,postcode,null,null,demo);
    }
    public RegisterOptForm() {
    }

    public String getEntityType() {
        return entityType;
    }

    public void setEntityType(String entityType) {
        this.entityType = entityType;
    }

    public String getOptId() {
        return optId;
    }

    public void setOptId(String optId) {
        this.optId = optId;
    }

    public String getOptName() {
        return optName;
    }

    public void setOptName(String optName) {
        this.optName = optName;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }
}
