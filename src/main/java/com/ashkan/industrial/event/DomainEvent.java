package com.ashkan.industrial.event;

import java.time.Instant;

public record DomainEvent(String type, String entity, Long entityId, String actor, Instant occurredAt) {
    public static DomainEvent of(String type,String entity,Long entityId,String actor){
        return new DomainEvent(type,entity,entityId,actor,Instant.now());
    }
}
