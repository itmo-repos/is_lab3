package ru.itmo.is.persistence;

import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;

@RequestScoped
public class TransactionRunner {

    private static final Logger LOG = Logger.getLogger(TransactionRunner.class.getName());

    @Inject
    EntityManager em;

    private CompletionActions current;

    public void holdUntilCompletion(Object key, Runnable acquire, Runnable release) {
        Map<Object, Runnable> releases = requireCurrent().releases;
        if (!releases.containsKey(key)) {
            acquire.run();
            releases.put(key, release);
        }
    }

    public void afterCommit(Runnable action) {
        requireCurrent().afterCommit.add(action);
    }

    public <T> T run(Supplier<T> action) {
        var transaction = em.getTransaction();
        if (transaction.isActive()) {
            try {
                return action.get();
            } catch (RuntimeException | Error failure) {
                transaction.setRollbackOnly();
                throw failure;
            }
        }

        CompletionActions actions = new CompletionActions();
        transaction.begin();
        current = actions;
        T result;
        try {
            result = action.get();
            transaction.commit();
        } catch (RuntimeException | Error failure) {
            if (transaction.isActive()) {
                try {
                    transaction.rollback();
                } catch (RuntimeException rollbackFailure) {
                    failure.addSuppressed(rollbackFailure);
                }
            }
            throw failure;
        } finally {
            current = null;
            runActions(actions.releases.values());
        }
        runActions(actions.afterCommit);
        return result;
    }

    public void run(Runnable action) {
        run(() -> {
            action.run();
            return null;
        });
    }

    private CompletionActions requireCurrent() {
        if (current == null) {
            throw new IllegalStateException("Действие требует активной транзакции");
        }
        return current;
    }

    private void runActions(Iterable<Runnable> actions) {
        for (Runnable action : actions) {
            try {
                action.run();
            } catch (RuntimeException failure) {
                LOG.log(Level.WARNING, "Ошибка действия при завершении транзакции", failure);
            }
        }
    }

    private static final class CompletionActions {
        final Map<Object, Runnable> releases = new LinkedHashMap<>();
        final List<Runnable> afterCommit = new ArrayList<>();
    }
}
