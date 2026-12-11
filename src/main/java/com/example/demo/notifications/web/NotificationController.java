package com.example.demo.notifications.web;

import com.example.demo.notifications.application.NotificationService;
import com.example.demo.identity.api.IdentityApi;
import com.example.demo.organizations.api.OrganizationApi;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.security.access.AccessDeniedException;
import java.util.Map;

@Controller @RequestMapping("/notifications")
public class NotificationController {
    private final NotificationService notifications;
    private final IdentityApi identity;
    private final OrganizationApi organizations;
    public NotificationController(NotificationService notifications,IdentityApi identity,OrganizationApi organizations){this.notifications=notifications;this.identity=identity;this.organizations=organizations;}
    @GetMapping
    public String index(@RequestParam(defaultValue="all") String filter,@RequestParam(defaultValue="0") int page,
                        @RequestParam(defaultValue="received") String view,@RequestParam(required=false) Long ticket,Model model){
        var user=identity.getCurrentUser();model.addAttribute("currentUser",user);model.addAttribute("activeSection","notifications");
        if(user.organizationId()!=null)organizations.findById(user.organizationId()).ifPresent(org->model.addAttribute("currentOrganizationName",org.name()));
        boolean unread="unread".equals(filter);model.addAttribute("notificationFilter",unread?"unread":"all");
        boolean sent="sent".equals(view);model.addAttribute("notificationView",sent?"sent":"received");model.addAttribute("notificationTicket",sent?ticket:null);
        if(sent){
            var sentPage=notifications.sent(page,ticket);model.addAttribute("notificationPage",sentPage);model.addAttribute("notificationTicket",ticket);
            var names=new java.util.HashMap<String,String>();
            for(var notice:sentPage)names.computeIfAbsent(notice.recipientCode(),code->organizations.findById(code).map(org->org.name()).orElse(code));
            model.addAttribute("notificationRecipientNames",names);
            var types=new java.util.HashMap<String,String>();
            for(var notice:sentPage)organizations.findById(notice.recipientCode()).ifPresent(org->types.put(notice.recipientCode(),org.type()));
            model.addAttribute("notificationRecipientTypes",types);
        }else model.addAttribute("notificationPage",notifications.inbox(unread,page));
        return "notifications/index";
    }
    @GetMapping("/unread-count") @ResponseBody
    public Map<String,Long> unreadCount(){return Map.of("unreadCount",notifications.unreadCount());}
    @GetMapping("/sent/read-status") @ResponseBody
    public Map<String,java.util.List<NotificationService.ReadStatus>> sentReadStatus(@RequestParam java.util.List<Long> ids){return Map.of("statuses",notifications.sentReadStatuses(ids));}
    @PostMapping("/{id}/read")
    public String markRead(@PathVariable Long id,RedirectAttributes feedback){try{notifications.markRead(id);}catch(AccessDeniedException e){feedback.addFlashAttribute("errorMessage",e.getMessage());}return "redirect:/notifications";}
    @PostMapping("/read-all")
    public String markAllRead(RedirectAttributes feedback){notifications.markAllRead();feedback.addFlashAttribute("successMessage","Notifiche segnate come lette per il tuo account.");return "redirect:/notifications";}
    @PostMapping("/{id}/open")
    public String open(@PathVariable Long id,RedirectAttributes feedback){
        try{var target=notifications.open(id);if(target!=null)return "redirect:/requests/"+target.requestId()+"?panel="+target.panel();
            feedback.addFlashAttribute("errorMessage","Il ticket non è più disponibile per la tua organizzazione.");
        }catch(AccessDeniedException e){feedback.addFlashAttribute("errorMessage",e.getMessage());}
        return "redirect:/notifications";
    }
    @ExceptionHandler(IllegalArgumentException.class) @ResponseStatus(org.springframework.http.HttpStatus.BAD_REQUEST) @ResponseBody
    public Map<String,String> invalid(IllegalArgumentException exception){return Map.of("error",exception.getMessage());}
    @ExceptionHandler(AccessDeniedException.class)
    public String denied(AccessDeniedException exception,RedirectAttributes feedback){feedback.addFlashAttribute("errorMessage",exception.getMessage());return "redirect:/notifications";}
}
