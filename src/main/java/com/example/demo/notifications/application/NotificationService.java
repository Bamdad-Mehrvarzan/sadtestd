package com.example.demo.notifications.application;

import com.example.demo.common.events.RequestWorkflowEvent.Kind;
import com.example.demo.identity.api.*;
import com.example.demo.notifications.domain.*;
import com.example.demo.notifications.infrastructure.*;
import com.example.demo.requests.domain.ServiceRequestRepository;
import org.springframework.data.domain.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDateTime;
import java.util.*;
import java.time.format.DateTimeFormatter;
import com.example.demo.requests.domain.ServiceRequest;

@Service @Transactional
public class NotificationService {
    public static final String BANCO="ROLE:BANCO";
    private final NotificationRepository notifications;
    private final NotificationReadRepository reads;
    private final IdentityApi identity;
    private final ServiceRequestRepository requests;
    public NotificationService(NotificationRepository notifications,NotificationReadRepository reads,IdentityApi identity,ServiceRequestRepository requests){
        this.notifications=notifications;this.reads=reads;this.identity=identity;this.requests=requests;
    }
    public static String organization(String optId){
        if(optId==null||optId.isBlank())throw new IllegalArgumentException("Organizzazione mancante.");
        return "ORG:"+optId.strip().toUpperCase(Locale.ROOT);
    }
    private String recipient(CurrentUser user){return user.isBanco()?BANCO:organization(user.organizationId());}
    private String username(CurrentUser user){return user.username().toLowerCase(Locale.ROOT);}
    @Transactional(readOnly=true)
    public long unreadCount(){var user=identity.getCurrentUser();return notifications.countUnread(recipient(user),username(user));}
    public record Item(Long id,String title,String message,String requestCode,LocalDateTime createdAt,Kind kind,boolean read) {}
    @Transactional(readOnly=true)
    public Page<Item> inbox(boolean unread,int page){
        var user=identity.getCurrentUser();
        return notifications.findInbox(recipient(user),username(user),unread,PageRequest.of(Math.max(0,page),12,Sort.by(Sort.Order.desc("createdAt"),Sort.Order.desc("id"))))
                .map(n->new Item(n.getId(),n.getTitle(),n.getMessage(),n.getRequestCode(),n.getCreatedAt(),n.getKind(),reads.existsById(new NotificationRead.Key(n.getId(),username(user)))));
    }
    private void requireBanco(){if(!identity.getCurrentUser().isBanco())throw new AccessDeniedException("Le conferme di lettura sono riservate al Banco.");}
    public record ReadStatus(Long id,boolean read,String readBy,LocalDateTime readAt,String readAtLabel,int readerCount) {}
    public record SentItem(Long id,String title,String message,Long requestId,String requestCode,String panel,
            LocalDateTime createdAt,String recipientCode,String recipientRole,boolean ticketAvailable,ReadStatus receipt) {}
    private Map<Long,ReadStatus> readStatuses(List<AppNotification> sent){
        var receipts=new HashMap<Long,List<NotificationRead>>();
        if(!sent.isEmpty())for(var receipt:reads.findReceipts(sent.stream().map(AppNotification::getId).toList()))
            receipts.computeIfAbsent(receipt.getId().getNotificationId(),key->new ArrayList<>()).add(receipt);
        var result=new HashMap<Long,ReadStatus>();
        for(var notice:sent){
            var confirmed=receipts.getOrDefault(notice.getId(),List.of());
            var first=confirmed.isEmpty()?null:confirmed.getFirst();
            result.put(notice.getId(),new ReadStatus(notice.getId(),first!=null,
                    first==null?null:first.getId().getUsername(),first==null?null:first.getReadAt(),
                    first==null?null:first.getReadAt().format(DateTimeFormatter.ofPattern("dd/MM/yyyy · HH:mm")),confirmed.size()));
        }
        return result;
    }
    private String recipientRole(AppNotification notice,String code,Optional<ServiceRequest> request){
        return switch(notice.getKind()){
            case REQUEST_STARTED -> "OPT richiedente";
            case ASSIGNED,REVOKED,CANCELLED -> "OPT erogatrice";
            default -> request.map(ticket->{
                boolean requester=code.equalsIgnoreCase(ticket.getOptId()),provider=code.equalsIgnoreCase(ticket.getAssignedProviderOptId());
                return requester&&provider?"OPT richiedente ed erogatrice":requester?"OPT richiedente":provider?"OPT erogatrice":"OPT destinataria";
            }).orElse("OPT destinataria");
        };
    }
    @Transactional(readOnly=true)
    public Page<SentItem> sent(int page,Long ticket){
        requireBanco();
        var sent=notifications.findSent(ticket,PageRequest.of(Math.max(0,page),12,Sort.by(Sort.Order.desc("createdAt"),Sort.Order.desc("id"))));
        var states=readStatuses(sent.getContent());
        var tickets=new HashMap<Long,Optional<ServiceRequest>>();
        return sent.map(notice->{
            String code=notice.getRecipientKey().substring("ORG:".length());
            var request=tickets.computeIfAbsent(notice.getRequestId(),requests::findById);
            return new SentItem(notice.getId(),notice.getTitle(),notice.getMessage(),notice.getRequestId(),notice.getRequestCode(),notice.getPanel(),
                    notice.getCreatedAt(),code,recipientRole(notice,code,request),request.isPresent(),states.get(notice.getId()));
        });
    }
    @Transactional(readOnly=true)
    public List<ReadStatus> sentReadStatuses(List<Long> ids){
        requireBanco();
        if(ids==null||ids.size()>50)throw new IllegalArgumentException("Richiedi al massimo 50 conferme per volta.");
        if(ids.isEmpty())return List.of();
        return List.copyOf(readStatuses(notifications.findSentByIds(ids)).values());
    }
    private AppNotification owned(Long id,CurrentUser user){return notifications.findOwnedForUpdate(id,recipient(user)).orElseThrow(()->new AccessDeniedException("Notifica non disponibile per il tuo account."));}
    private void mark(AppNotification notification,CurrentUser user){
        var key=new NotificationRead.Key(notification.getId(),username(user));
        if(!reads.existsById(key))reads.save(new NotificationRead(notification.getId(),username(user)));
    }
    public void markRead(Long id){var user=identity.getCurrentUser();mark(owned(id,user),user);}
    public void markAllRead(){
        var user=identity.getCurrentUser();
        for(var notification:notifications.findUnreadForUpdate(recipient(user),username(user)))mark(notification,user);
    }
    public record Target(Long requestId,String panel) {}
    public Target open(Long id){
        var user=identity.getCurrentUser();var notification=owned(id,user);mark(notification,user);
        return requests.findById(notification.getRequestId()).filter(request->user.isBanco()
                || user.organizationId()!=null && (user.organizationId().equalsIgnoreCase(request.getOptId()) || user.organizationId().equalsIgnoreCase(request.getAssignedProviderOptId())))
                .map(request->new Target(request.getId(),notification.getPanel())).orElse(null);
    }
}
