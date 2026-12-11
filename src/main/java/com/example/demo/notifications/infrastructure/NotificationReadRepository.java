package com.example.demo.notifications.infrastructure;

import com.example.demo.notifications.domain.NotificationRead;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import java.util.*;

public interface NotificationReadRepository extends JpaRepository<NotificationRead,NotificationRead.Key> {
    @Query("select r from NotificationRead r where r.id.notificationId in :ids order by r.readAt asc,r.id.username asc")
    List<NotificationRead> findReceipts(Collection<Long> ids);
}
