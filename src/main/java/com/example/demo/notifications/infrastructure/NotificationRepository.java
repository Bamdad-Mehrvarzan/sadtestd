package com.example.demo.notifications.infrastructure;

import com.example.demo.notifications.domain.AppNotification;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import java.util.*;

public interface NotificationRepository extends JpaRepository<AppNotification,Long> {
    @Query("select count(n) from AppNotification n where n.recipientKey=:recipient and not exists (select r from NotificationRead r where r.id.notificationId=n.id and r.id.username=:username)")
    long countUnread(String recipient,String username);
    @Query("select n from AppNotification n where n.recipientKey=:recipient and (:unread=false or not exists (select r from NotificationRead r where r.id.notificationId=n.id and r.id.username=:username))")
    Page<AppNotification> findInbox(String recipient,String username,boolean unread,Pageable pageable);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select n from AppNotification n where n.id=:id and n.recipientKey=:recipient")
    Optional<AppNotification> findOwnedForUpdate(Long id,String recipient);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select n from AppNotification n where n.recipientKey=:recipient and not exists (select r from NotificationRead r where r.id.notificationId=n.id and r.id.username=:username) order by n.id")
    List<AppNotification> findUnreadForUpdate(String recipient,String username);
    // Current workflow notifications addressed to organizations are communications from Banco.
    @Query("select n from AppNotification n where n.recipientKey like 'ORG:%' and (:ticket is null or n.requestId=:ticket)")
    Page<AppNotification> findSent(Long ticket,Pageable pageable);
    @Query("select n from AppNotification n where n.id in :ids and n.recipientKey like 'ORG:%'")
    List<AppNotification> findSentByIds(Collection<Long> ids);
}
