package ru.itmo.is.service;

import jakarta.annotation.PreDestroy;
import jakarta.annotation.Resource;
import jakarta.enterprise.concurrent.ManagedScheduledExecutorService;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.context.Initialized;
import jakarta.enterprise.context.control.RequestContextController;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.inject.Instance;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;
import ru.itmo.is.importfile.ImportFileStorage;
import ru.itmo.is.persistence.TransactionRunner;
import software.amazon.awssdk.core.exception.SdkException;

@ApplicationScoped
public class ImportCleanup {

    enum Cleanup { DISCARD_KEY, DELETE_NOW, RETRY_LATER }

    private static final Logger LOG = Logger.getLogger(ImportCleanup.class.getName());

    @Resource(lookup = "java:comp/DefaultManagedScheduledExecutorService")
    ManagedScheduledExecutorService executor;

    @Inject
    Instance<RequestContextController> requestContexts;
    @Inject
    TransactionRunner transactions;
    @Inject
    EntityManager em;
    @Inject
    ImportFileStorage files;

    private ScheduledFuture<?> recovery;

    void start(@Observes @Initialized(ApplicationScoped.class) Object event) {
        recovery = executor.scheduleWithFixedDelay(this::recover, 10, 10, TimeUnit.SECONDS);
    }

    @PreDestroy
    void stop() {
        if (recovery != null) {
            recovery.cancel(true);
        }
    }

    void abort(long id, Cleanup cleanup, RuntimeException cause) {
        try {
            transactions.run(() -> {
                List<?> keys = em.createNativeQuery("""
                        SELECT file_key FROM is_lab2_import_operation
                        WHERE id = ?1 AND status = 'PENDING'
                        FOR UPDATE
                        """).setParameter(1, id).getResultList();
                if (keys.isEmpty()) {
                    return;
                }

                boolean keepKey = cleanup == Cleanup.RETRY_LATER;
                if (cleanup == Cleanup.DELETE_NOW) {
                    try {
                        files.delete((String) keys.get(0));
                    } catch (SdkException failure) {
                        cause.addSuppressed(failure);
                        keepKey = true;
                    }
                }
                markFailed(id, keepKey);
            });
        } catch (RuntimeException failure) {
            // Если результат коммита неизвестен, решение примет восстановление после запуска БД.
            cause.addSuppressed(failure);
        }
    }

    private void recover() {
        RequestContextController context = requestContexts.get();
        boolean activated = context.activate();
        try {
            for (int i = 0; i < 8 && transactions.run(this::recoverOne); i++) {
                // Каждая запись очищается в своей транзакции.
            }
        } catch (RuntimeException failure) {
            LOG.log(Level.WARNING, "Очистка файлов импорта будет повторена", failure);
        } finally {
            if (activated) {
                context.deactivate();
            }
            requestContexts.destroy(context);
        }
    }

    private boolean recoverOne() {
        List<?> rows = em.createNativeQuery("""
                SELECT id, file_key FROM is_lab2_import_operation
                WHERE status IN ('PENDING', 'FAILED') AND file_key IS NOT NULL
                  AND cleanup_after <= CURRENT_TIMESTAMP
                ORDER BY cleanup_after, id
                LIMIT 1
                FOR UPDATE SKIP LOCKED
                """).getResultList();
        if (rows.isEmpty()) {
            return false;
        }
        Object[] row = (Object[]) rows.get(0);
        files.delete((String) row[1]);
        markFailed(((Number) row[0]).longValue(), false);
        return true;
    }

    private void markFailed(long id, boolean keepKey) {
        em.createNativeQuery("""
                UPDATE is_lab2_import_operation
                SET status = 'FAILED',
                    file_key = CASE WHEN ?2 THEN file_key ELSE NULL END,
                    cleanup_after = CURRENT_TIMESTAMP + INTERVAL '1 minute'
                WHERE id = ?1
                """)
                .setParameter(1, id)
                .setParameter(2, keepKey)
                .executeUpdate();
    }
}
