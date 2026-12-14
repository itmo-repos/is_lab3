package ru.itmo.is.persistence;

import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import java.util.function.Supplier;

@RequestScoped
public class TransactionRunner {

    @Inject
    EntityManager em;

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

        transaction.begin();
        try {
            T result = action.get();
            transaction.commit();
            return result;
        } catch (RuntimeException | Error failure) {
            if (transaction.isActive()) {
                try {
                    transaction.rollback();
                } catch (RuntimeException rollbackFailure) {
                    failure.addSuppressed(rollbackFailure);
                }
            }
            throw failure;
        }
    }

    public void run(Runnable action) {
        run(() -> {
            action.run();
            return null;
        });
    }
}
