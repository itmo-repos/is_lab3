package ru.itmo.is.persistence;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.context.Initialized;
import jakarta.enterprise.context.RequestScoped;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.inject.Disposes;
import jakarta.enterprise.inject.Produces;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.Persistence;
import java.util.Map;

@ApplicationScoped
public class JpaResources {

    private HikariDataSource pool;
    private EntityManagerFactory factory;

    // CDI создаёт bean и открывает пул при развёртывании приложения.
    void start(@Observes @Initialized(ApplicationScoped.class) Object event) {
    }

    @PostConstruct
    void open() {
        HikariConfig config = new HikariConfig();
        config.setJdbcUrl(requiredEnv("LAB3_JDBC_URL"));
        config.setUsername(requiredEnv("LAB3_DB_USER"));
        config.setPassword(requiredEnv("LAB3_DB_PASSWORD"));
        config.setPoolName("Lab3Pool");
        config.setMinimumIdle(1);
        config.setMaximumPoolSize(5);
        config.setConnectionTimeout(5_000);

        pool = new HikariDataSource(config);
        try {
            factory = Persistence.createEntityManagerFactory("lab3",
                    Map.of("jakarta.persistence.nonJtaDataSource", pool));
        } catch (RuntimeException | Error failure) {
            pool.close();
            throw failure;
        }
    }

    @Produces
    @RequestScoped
    EntityManager openEntityManager() {
        return factory.createEntityManager();
    }

    void closeEntityManager(@Disposes EntityManager em) {
        em.close();
    }

    @PreDestroy
    void close() {
        try {
            factory.close();
        } finally {
            pool.close();
        }
    }

    private static String requiredEnv(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("Задайте переменную окружения " + name);
        }
        return value;
    }
}
