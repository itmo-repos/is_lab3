package ru.itmo.is.auth;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import org.bouncycastle.crypto.generators.Argon2BytesGenerator;
import org.bouncycastle.crypto.params.Argon2Parameters;
import ru.itmo.is.persistence.TransactionRunner;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.List;

@ApplicationScoped
public class AccountService {

    private final SecureRandom random = new SecureRandom();

    @Inject
    EntityManager em;

    @Inject
    TransactionRunner transactions;

    public boolean register(String username, String password) {
        byte[] salt = new byte[16];
        random.nextBytes(salt);
        Account.Role role = "admin".equals(username) ? Account.Role.ADMIN : Account.Role.USER;
        byte[] passwordHash = hash(password, salt);

        return transactions.run(() -> em.createNativeQuery("""
                INSERT INTO is_lab3_account (username, salt, password_hash, role)
                VALUES (?1, ?2, ?3, ?4)
                ON CONFLICT (username) DO NOTHING
                """)
                .setParameter(1, username)
                .setParameter(2, salt)
                .setParameter(3, passwordHash)
                .setParameter(4, role.name())
                .executeUpdate() == 1);
    }

    public Account authenticate(String username, String password) {
        List<?> accounts = em.createNativeQuery("""
                SELECT id, role, salt, password_hash
                FROM is_lab3_account WHERE username = ?1
                """)
                .setParameter(1, username)
                .getResultList();
        Object[] row = accounts.isEmpty() ? null : (Object[]) accounts.get(0);
        byte[] salt = row == null ? new byte[16] : (byte[]) row[2];
        byte[] expected = row == null ? new byte[32] : (byte[]) row[3];

        if (!MessageDigest.isEqual(hash(password, salt), expected) || row == null) {
            return null;
        }
        return new Account(((Number) row[0]).longValue(), username, Account.Role.valueOf((String) row[1]));
    }

    private byte[] hash(String password, byte[] salt) {
        Argon2Parameters parameters = new Argon2Parameters.Builder(Argon2Parameters.ARGON2_id)
                .withSalt(salt)
                .withMemoryAsKB(19 * 1024)
                .withIterations(2)
                .withParallelism(1)
                .build();
        Argon2BytesGenerator generator = new Argon2BytesGenerator();
        generator.init(parameters);
        byte[] result = new byte[32];
        generator.generateBytes(password.getBytes(StandardCharsets.UTF_8), result);
        return result;
    }
}
