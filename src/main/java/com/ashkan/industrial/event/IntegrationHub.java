package com.ashkan.industrial.event;

import com.ashkan.industrial.notifications.NotificationRepository;
import com.ashkan.industrial.security.SecurityContext;
import com.ashkan.industrial.webhook.WebhookRepository;
import java.sql.SQLException;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/** Enterprise integration hub: durable outbox + in-process handlers + retry. */
public final class IntegrationHub {
    private final SecurityContext security;
    private final IntegrationRepository repository;
    private final List<Consumer<DomainEvent>> handlers=new CopyOnWriteArrayList<>();
    public IntegrationHub(SecurityContext security){this.security=security;this.repository=new IntegrationRepository(security);registerDefaultHandlers();}
    public IntegrationRepository repository(){return repository;}
    public void register(Consumer<DomainEvent> handler){if(handler!=null)handlers.add(handler);}
    public long publish(DomainEvent event){
        try{long id=repository.append(event);dispatch(id,event);return id;}catch(Exception e){return -1;}
    }
    private void dispatch(long id,DomainEvent event){
        try{for(Consumer<DomainEvent> h:handlers)h.accept(event);repository.markDelivered(id); new WebhookRepository(null).enqueueForEvent(id,event.type());}catch(Exception e){try{repository.markFailed(id,e.getMessage());}catch(SQLException ignored){}}}
    public int retryFailed(int limit){int n=0;try{for(IntegrationRepository.Row r:repository.list("FAILED",limit)){repository.markPending(r.id());DomainEvent e=new DomainEvent(r.eventType(),r.entity(),r.entityId(),r.actor(),java.time.Instant.parse(r.occurredAt()));dispatch(r.id(),e);n++;}}catch(Exception ignored){}return n;}
    private void registerDefaultHandlers(){
        register(event->{
            if(security==null||!security.can("NOTIFICATION_VIEW"))return;
            if(event.type().startsWith("ERP_RECORD_")){
                try { new NotificationRepository(security).createIntegrationAlert(event); } catch(Exception ignored) {}
            }
        });
    }
}
