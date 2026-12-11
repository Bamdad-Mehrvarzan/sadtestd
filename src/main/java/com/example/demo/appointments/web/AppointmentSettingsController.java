package com.example.demo.appointments.web;

import com.example.demo.appointments.application.OfferingAppointmentService;
import com.example.demo.appointments.domain.AppointmentSettings;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class AppointmentSettingsController {
    private final OfferingAppointmentService offerings;
    public AppointmentSettingsController(OfferingAppointmentService offerings) { this.offerings=offerings; }
    @PostMapping("/requests/organizations/{organizationId}/services")
    public String associate(@PathVariable String organizationId, @RequestParam String measureCode, RedirectAttributes feedback) {
        try {
            offerings.associate(organizationId,measureCode);
            feedback.addFlashAttribute("successMessage","Misura associata all’erogatore.");
        } catch (IllegalArgumentException e) { feedback.addFlashAttribute("errorMessage",e.getMessage()); }
        return "redirect:/requests?section=organizations&organization="+org.springframework.web.util.UriUtils.encodeQueryParam(organizationId,java.nio.charset.StandardCharsets.UTF_8);
    }
    @PostMapping("/requests/organizations/{organizationId}/appointment-settings")
    public String save(@PathVariable String organizationId, @RequestParam String measureCode,
                       @RequestParam(defaultValue="false") boolean onlineAvailable,
                       @RequestParam(defaultValue="false") boolean inPersonAvailable,
                       @RequestParam(required=false) String platform, @RequestParam(required=false) String meetingUrl,
                       @RequestParam(required=false) String address, RedirectAttributes feedback) {
        try {
            offerings.save(organizationId,measureCode,new AppointmentSettings(onlineAvailable,inPersonAvailable,platform,meetingUrl,address));
            feedback.addFlashAttribute("successMessage","Promemoria riservati salvati. Comunica le disponibilità nel singolo incarico.");
        } catch (IllegalArgumentException e) { feedback.addFlashAttribute("errorMessage",e.getMessage()); }
        return "redirect:/requests?section=services";
    }
}
