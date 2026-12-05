package com.ashkan.industrial.event;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

public final class DomainEventBus {
    private static final List<Consumer<DomainEvent>> listeners = new CopyOnWriteArrayList<>();
    private DomainEventBus() {}
    public static void subscribe(Consumer<DomainEvent> listener){ listeners.add(listener); }
    public static void publish(DomainEvent event){ listeners.forEach(l -> l.accept(event)); }
}
