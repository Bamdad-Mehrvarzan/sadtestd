package com.example.demo.requests.web;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class CreateRequestForm extends com.example.demo.appointments.web.AppointmentAvailabilityForm {

    private String assistedPhone;
    private String assistedEmail;
    public String getAssistedPhone(){return assistedPhone;}
    public void setAssistedPhone(String value){assistedPhone=com.example.demo.requests.domain.AssistedContact.clean(value);}
    public String getAssistedEmail(){return assistedEmail;}
    public void setAssistedEmail(String value){assistedEmail=com.example.demo.requests.domain.AssistedContact.clean(value);}
    @jakarta.validation.constraints.AssertTrue(message="Inserisci almeno un recapito valido dell’assistito: telefono (7–15 cifre) oppure email. Se compili entrambi, verifica entrambi i recapiti.")
    public boolean isContactValid(){
        try{new com.example.demo.requests.domain.AssistedContact(assistedPhone,assistedEmail);return true;}
        catch(IllegalArgumentException e){return false;}
    }
    private String optId;

    @NotBlank(message = "Seleziona una misura valida")
    private String measureCode;

    @Size(max = 1000, message = "La descrizione può contenere al massimo 1000 caratteri")
    private String description;

    /**
     * "SINGOLO" (Persona singola) o "NUCLEO_FAMILIARE" (Famiglia).
     */
    private String beneficiaryType = "SINGOLO";

    @Min(value = 1, message = "Il numero di persone deve essere almeno 1")
    private Integer peopleCount = 1;

    @Size(max = 100, message = "Il comune può contenere al massimo 100 caratteri")
    private String originMunicipality;

    public String getOptId() {
        return optId;
    }

    public void setOptId(String optId) {
        this.optId = optId;
    }

    public String getMeasureCode() {
        return measureCode;
    }

    public void setMeasureCode(String measureCode) {
        this.measureCode = measureCode;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getBeneficiaryType() {
        return beneficiaryType != null ? beneficiaryType : "SINGOLO";
    }

    public void setBeneficiaryType(String beneficiaryType) {
        this.beneficiaryType = beneficiaryType;
    }

    public Integer getPeopleCount() {
        return peopleCount != null ? peopleCount : 1;
    }

    public void setPeopleCount(Integer peopleCount) {
        this.peopleCount = peopleCount;
    }

    public String getOriginMunicipality() {
        return originMunicipality;
    }

    public void setOriginMunicipality(String originMunicipality) {
        this.originMunicipality = originMunicipality;
    }
}
