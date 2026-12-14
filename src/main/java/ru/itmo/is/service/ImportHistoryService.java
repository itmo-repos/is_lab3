package ru.itmo.is.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import java.util.ArrayList;
import java.util.List;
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
                SELECT operation.id, operation.status, account.username, operation.added_count
                FROM is_lab2_import_operation operation
                JOIN is_lab2_account account ON account.id = operation.account_id
                """;
        if (!admin) {
            sql += "WHERE operation.account_id = ?1\n";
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
                    (Integer) fields[3]
            ));
        }
        return result;
    }

    public ImportOperationDto recordSuccess(Account account, int count) {
        if (!em.getTransaction().isActive()) {
            throw new IllegalStateException("Запись об успехе требует транзакции импорта");
        }
        Number id = (Number) em.createNativeQuery("""
                INSERT INTO is_lab2_import_operation (account_id, status, added_count)
                VALUES (?1, 'SUCCEEDED', ?2)
                RETURNING id
                """)
                .setParameter(1, account.id())
                .setParameter(2, count)
                .getSingleResult();
        return new ImportOperationDto(id.longValue(), ImportOperationDto.Status.SUCCEEDED, account.username(), count);
    }

    public void recordFailure(Account account) {
        transactions.run(() -> {
            em.createNativeQuery("""
                    INSERT INTO is_lab2_import_operation (account_id, status)
                    VALUES (?1, 'FAILED')
                    """)
                    .setParameter(1, account.id())
                    .executeUpdate();
        });
    }
}
