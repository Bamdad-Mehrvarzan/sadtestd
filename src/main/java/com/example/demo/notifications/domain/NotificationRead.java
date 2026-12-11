package com.example.demo.notifications.domain;

import jakarta.persistence.*;
import java.io.Serializable;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Objects;

@Entity @Table(name="notification_reads")
public class NotificationRead {
    @Embeddable
    public static class Key implements Serializable {
        @Column(name="notification_id") private Long notificationId;
        @Column(name="reader_username",length=255) private String username;
        protected Key() {}
        public Key(Long notificationId,String username){this.notificationId=notificationId;this.username=username;}
        public Long getNotificationId(){return notificationId;}
        public String getUsername(){return username;}
        @Override public boolean equals(Object other){return other instanceof Key key && Objects.equals(notificationId,key.notificationId) && Objects.equals(username,key.username);}
        @Override public int hashCode(){return Objects.hash(notificationId,username);}
    }
    @EmbeddedId private Key id;
    @Column(nullable=false) private LocalDateTime readAt;
    protected NotificationRead() {}
    public NotificationRead(Long notificationId,String username){id=new Key(notificationId,username);readAt=LocalDateTime.now(ZoneId.of("Europe/Rome"));}
    public Key getId(){return id;}
    public LocalDateTime getReadAt(){return readAt;}
}
