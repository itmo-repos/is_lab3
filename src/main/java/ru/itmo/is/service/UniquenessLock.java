package ru.itmo.is.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import java.util.Map;
import java.util.concurrent.Semaphore;
import ru.itmo.is.persistence.TransactionRunner;

@ApplicationScoped
public class UniquenessLock {

    public enum Rule { DRAFT, UNNAMED_LOCATION, PERSON }

    private final Map<Rule, Semaphore> permits = Map.of(
            Rule.DRAFT, new Semaphore(1, true),
            Rule.UNNAMED_LOCATION, new Semaphore(1, true),
            Rule.PERSON, new Semaphore(1, true)
    );

    @Inject
    TransactionRunner transactions;

    public void acquire(Rule rule) {
        Semaphore permit = permits.get(rule);
        transactions.holdUntilCompletion(rule, permit::acquireUninterruptibly, permit::release);
    }
}
