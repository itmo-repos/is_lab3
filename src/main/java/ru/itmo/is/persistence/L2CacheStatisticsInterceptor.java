package ru.itmo.is.persistence;

import jakarta.annotation.Priority;
import jakarta.inject.Inject;
import jakarta.interceptor.AroundInvoke;
import jakarta.interceptor.Interceptor;
import jakarta.interceptor.InvocationContext;
import java.util.logging.Level;
import java.util.logging.Logger;

@LogL2Cache
@Interceptor
@Priority(Interceptor.Priority.APPLICATION)
public class L2CacheStatisticsInterceptor {

    private static final Logger LOG = Logger.getLogger(L2CacheStatisticsInterceptor.class.getName());

    @Inject
    JpaResources resources;

    @AroundInvoke
    Object logStatistics(InvocationContext invocation) throws Exception {
        if (!Boolean.parseBoolean(System.getenv("LAB3_CACHE_STATS_LOG"))) {
            return invocation.proceed();
        }
        try {
            return invocation.proceed();
        } finally {
            try {
                LOG.info(() -> "JPA L2 " + invocation.getMethod().getDeclaringClass().getSimpleName()
                        + "." + invocation.getMethod().getName() + " " + resources.cacheStatistics());
            } catch (RuntimeException failure) {
                LOG.log(Level.WARNING, "Не удалось получить статистику L2-кэша", failure);
            }
        }
    }
}
