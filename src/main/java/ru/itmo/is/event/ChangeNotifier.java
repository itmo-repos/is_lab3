package ru.itmo.is.event;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Event;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import jakarta.ws.rs.sse.Sse;
import jakarta.ws.rs.sse.SseBroadcaster;
import jakarta.ws.rs.sse.SseEventSink;
import ru.itmo.is.persistence.TransactionRunner;

@ApplicationScoped
public class ChangeNotifier {

    @Inject
    TransactionRunner transactions;

    @Inject
    Event<ChangedEvent> events;

    private Sse sse;
    private SseBroadcaster broadcaster;

    public synchronized void subscribe(Sse sse, SseEventSink sink) {
        if (broadcaster == null) {
            this.sse = sse;
            this.broadcaster = sse.newBroadcaster();
        }
        broadcaster.register(sink);
    }

    public void changed(String entity) {
        transactions.afterCommit(() -> events.fire(new ChangedEvent(entity)));
    }

    public synchronized void onChange(@Observes ChangedEvent event) {
        if (broadcaster != null) {
            broadcaster.broadcast(sse.newEventBuilder().name("changed").data(event.entity()).build());
        }
    }
}
