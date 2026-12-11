package com.example.demo.notifications.web;

import com.example.demo.notifications.application.NotificationService;
import com.example.demo.identity.api.IdentityApi;
import com.example.demo.requests.web.RequestController;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

@ControllerAdvice(assignableTypes={RequestController.class,NotificationController.class})
public class NotificationModelAdvice {
    private final NotificationService notifications;
    private final IdentityApi identity;
    public NotificationModelAdvice(NotificationService notifications,IdentityApi identity){this.notifications=notifications;this.identity=identity;}
    @ModelAttribute
    public void unreadNotifications(Model model){if(identity.findCurrentUser().isPresent())model.addAttribute("notificationUnreadCount",notifications.unreadCount());}
}
