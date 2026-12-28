package ru.itmo.is.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import ru.itmo.is.auth.Account;
import ru.itmo.is.dto.ImportOperationDto;
import ru.itmo.is.persistence.TransactionRunner;

@ApplicationScoped
public class ImportHistoryService {

    @Inject
    EntityManager em;

    @Inject
    TransactionRunner transactions;

    public List<ImportOperationDto> list(Account account) {
        boolean admin = account.role() == Account.Role.ADMIN;
        String sql = """
                SELECT operation.id, operation.status, account.username, operation.added_count,
                       operation.status = 'SUCCEEDED' AND operation.file_key IS NOT NULL
                FROM is_lab3_import_operation operation
                JOIN is_lab3_account account ON account.id = operation.account_id
                WHERE operation.status <> 'PENDING'
                """;
        if (!admin) {
            sql += "AND operation.account_id = ?1\n";
        }

        Query query = em.createNativeQuery(sql + "ORDER BY operation.id DESC");
        if (!admin) {
            query.setParameter(1, account.id());
        }

        List<ImportOperationDto> result = new ArrayList<>();
        List<?> rows = query.getResultList();
        for (Object row : rows) {
            Object[] fields = (Object[]) row;
            result.add(new ImportOperationDto(
                    ((Number) fields[0]).longValue(),
                    ImportOperationDto.Status.valueOf((String) fields[1]),
                    (String) fields[2],
                    (Integer) fields[3],
                    (Boolean) fields[4]
            ));
        }
        return result;
    }

    public Optional<String> findDownloadKey(Account account, long id) {
        boolean admin = account.role() == Account.Role.ADMIN;
        String sql = """
                SELECT file_key
                FROM is_lab3_import_operation
                WHERE id = ?1 AND status = 'SUCCEEDED' AND file_key IS NOT NULL
                """;
        if (!admin) {
            sql += "AND account_id = ?2";
        }
        Query query = em.createNativeQuery(sql).setParameter(1, id);
        if (!admin) {
            query.setParameter(2, account.id());
        }
        List<?> keys = query.getResultList();
        return keys.stream().map(String.class::cast).findFirst();
    }

    public long reserve(Account account, String key) {
        return transactions.run(() -> ((Number) em.createNativeQuery("""
                INSERT INTO is_lab3_import_operation (account_id, status, file_key)
                VALUES (?1, 'PENDING', ?2)
                RETURNING id
                """)
                .setParameter(1, account.id())
                .setParameter(2, key)
                .getSingleResult()).longValue());
    }

    public void lockPending(long id) {
        List<?> rows = em.createNativeQuery("""
                SELECT id FROM is_lab3_import_operation
                WHERE id = ?1 AND status = 'PENDING'
                FOR UPDATE
                """)
                .setParameter(1, id)
                .getResultList();
        if (rows.isEmpty()) {
            throw new IllegalStateException("Импорт уже завершён");
        }
    }

    public ImportOperationDto recordSuccess(Account account, long id, int count) {
        int updated = em.createNativeQuery("""
                UPDATE is_lab3_import_operation
                SET status = 'SUCCEEDED', added_count = ?2
                WHERE id = ?1 AND status = 'PENDING'
                """)
                .setParameter(1, id)
                .setParameter(2, count)
                .executeUpdate();
        if (updated != 1) {
            throw new IllegalStateException("Импорт уже завершён");
        }
        return new ImportOperationDto(id, ImportOperationDto.Status.SUCCEEDED, account.username(), count, true);
    }

    public void recordFailure(Account account) {
        transactions.run(() -> {
            em.createNativeQuery("""
                    INSERT INTO is_lab3_import_operation (account_id, status)
                    VALUES (?1, 'FAILED')
                    """)
                    .setParameter(1, account.id())
                    .executeUpdate();
        });
    }
}
