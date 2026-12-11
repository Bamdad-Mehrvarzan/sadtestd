package com.example.demo.appointments.web;

import com.example.demo.appointments.application.AppointmentService;
import com.example.demo.identity.api.IdentityApi;
import com.example.demo.requests.domain.InvalidStateTransitionException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/requests")
public class AppointmentController {
    private final AppointmentService appointments;
    private final IdentityApi identity;
    public AppointmentController(AppointmentService appointments, IdentityApi identity) { this.appointments=appointments; this.identity=identity; }
    @ExceptionHandler({org.springframework.dao.DataAccessException.class,org.springframework.transaction.TransactionException.class})
    public String storageFailure(RuntimeException failure,jakarta.servlet.http.HttpServletRequest request,RedirectAttributes feedback){
        feedback.addFlashAttribute("errorMessage","Salvataggio non riuscito. Riapri l’appuntamento e verifica lo stato prima di riprovare. Se il problema persiste, contatta il Banco.");
        feedback.addFlashAttribute("ticketPanel","appointment");
        if(request.getRequestURI().endsWith("/appointment-changes")){
            feedback.addFlashAttribute("changeReason",request.getParameter("reason"));
            feedback.addFlashAttribute("changeAlternatives",request.getParameter("alternatives"));
            feedback.addFlashAttribute("changeFormOpen",true);
        }else if(request.getRequestURI().endsWith("/appointment-changes/decline")){
            feedback.addFlashAttribute("changeDeclineReason",request.getParameter("reason"));
        }
        Object variables=request.getAttribute(org.springframework.web.servlet.HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE);
        if(variables instanceof java.util.Map<?,?> values && values.get("id")!=null){
            try{return "redirect:/requests/"+Long.parseLong(values.get("id").toString())+"?panel=appointment";}
            catch(NumberFormatException ignored){}
        }
        return "redirect:/requests";
    }
    @ExceptionHandler(com.example.demo.requests.application.RequestNotFoundException.class)
    public String missingRequest(RedirectAttributes feedback){
        feedback.addFlashAttribute("errorMessage","Richiesta non più disponibile.");return "redirect:/requests";
    }
    @PostMapping("/{id}/appointment-changes")
    public String requestChange(@PathVariable Long id,@RequestParam(defaultValue="") String reason,@RequestParam(defaultValue="") String alternatives,RedirectAttributes feedback){
        try{appointments.requestChange(id,reason,alternatives);feedback.addFlashAttribute("successMessage","Richiesta inviata al Banco. L’appuntamento attuale resta confermato.");}
        catch(IllegalArgumentException | InvalidStateTransitionException e){feedback.addFlashAttribute("errorMessage",e.getMessage());feedback.addFlashAttribute("changeReason",reason);feedback.addFlashAttribute("changeAlternatives",alternatives);feedback.addFlashAttribute("changeFormOpen",true);}
        feedback.addFlashAttribute("ticketPanel","appointment");return "redirect:/requests/"+id+"?panel=appointment";
    }
    @PostMapping("/{id}/appointment-changes/decline")
    public String declineChange(@PathVariable Long id,@RequestParam(defaultValue="") String reason,RedirectAttributes feedback){
        try{appointments.declineChange(id,reason);feedback.addFlashAttribute("successMessage","Esito comunicato ai destinatari dell’appuntamento.");}
        catch(IllegalArgumentException | InvalidStateTransitionException e){feedback.addFlashAttribute("errorMessage",e.getMessage());feedback.addFlashAttribute("changeDeclineReason",reason);}
        feedback.addFlashAttribute("ticketPanel","appointment");return "redirect:/requests/"+id+"?panel=appointment";
    }
    @PostMapping("/{id}/appointments")
    public String confirm(@PathVariable Long id, @ModelAttribute AppointmentForm form, RedirectAttributes feedback) {
        if (!identity.getCurrentUser().isBanco()) throw new AccessDeniedException("Solo il Banco può confermare gli appuntamenti.");
        try {
            appointments.confirm(id,form.toAppointment());
            feedback.addFlashAttribute("successMessage","Data, ora e modalità confermate. L’erogatore contatterà l’assistito per concordare luogo o piattaforma e link.");
        } catch (IllegalArgumentException | InvalidStateTransitionException e) {
            feedback.addFlashAttribute("errorMessage",e.getMessage());
            feedback.addFlashAttribute("appointmentForm",form);
            feedback.addFlashAttribute("appointmentModalOpen",true);
        }
        feedback.addFlashAttribute("ticketPanel","appointment");
        return "redirect:/requests/"+id;
    }
}
