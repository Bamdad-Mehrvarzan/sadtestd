package com.example.demo.notifications.domain;

import com.example.demo.common.events.RequestWorkflowEvent.Kind;
import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.time.ZoneId;

@Entity
@Table(name="app_notifications", indexes=@Index(name="idx_notification_recipient_time", columnList="recipient_key,created_at,id"))
public class AppNotification {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    @Column(name="recipient_key",nullable=false,length=160) private String recipientKey;
    @Column(nullable=false,length=100) private String title;
    @Column(nullable=false,length=500) private String message;
    @Column(name="request_id",nullable=false) private Long requestId;
    @Column(nullable=false,length=120) private String requestCode;
    @Column(nullable=false,length=20) private String panel;
    @Convert(converter=WorkflowKindConverter.class) @Column(nullable=false,length=64) private Kind kind;
    @Column(name="created_at",nullable=false) private LocalDateTime createdAt;
    protected AppNotification() {}
    public AppNotification(String recipientKey, String title, String message, RequestWorkflowEventData data) {
        this.recipientKey=recipientKey;this.title=title;this.message=message;
        this.requestId=data.requestId();this.requestCode=data.requestCode();this.panel=data.panel();this.kind=data.kind();
        this.createdAt=LocalDateTime.now(ZoneId.of("Europe/Rome"));
    }
    public record RequestWorkflowEventData(Long requestId,String requestCode,String panel,Kind kind) {}
    public Long getId(){return id;} public String getRecipientKey(){return recipientKey;}
    public String getTitle(){return title;} public String getMessage(){return message;}
    public Long getRequestId(){return requestId;} public String getRequestCode(){return requestCode;}
    public String getPanel(){return panel;} public Kind getKind(){return kind;}
    public LocalDateTime getCreatedAt(){return createdAt;}
}
