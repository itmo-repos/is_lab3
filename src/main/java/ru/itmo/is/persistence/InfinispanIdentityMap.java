package ru.itmo.is.persistence;

import org.eclipse.persistence.descriptors.ClassDescriptor;
import org.eclipse.persistence.internal.identitymaps.FullIdentityMap;
import org.eclipse.persistence.internal.sessions.AbstractSession;
import org.eclipse.persistence.sessions.Session;
import org.eclipse.persistence.sessions.SessionEvent;
import org.eclipse.persistence.sessions.SessionEventAdapter;
import org.infinispan.commons.dataconversion.MediaType;
import org.infinispan.configuration.cache.CacheMode;
import org.infinispan.configuration.cache.ConfigurationBuilder;
import org.infinispan.configuration.cache.StorageType;
import org.infinispan.manager.EmbeddedCacheManager;

public class InfinispanIdentityMap extends FullIdentityMap {

    private static final String MANAGER_PROPERTY = InfinispanIdentityMap.class.getName() + ".manager";

    public InfinispanIdentityMap(int size, ClassDescriptor descriptor, AbstractSession session, boolean isolated) {
        super(size, descriptor, session, isolated);
        if (!isolated) {
            var manager = (EmbeddedCacheManager) session.getProperty(MANAGER_PROPERTY);
            setCacheKeys(new InfinispanCacheKeys(manager.getCache(descriptor.getJavaClassName())));
        }
    }

    static void configure(Session session, EmbeddedCacheManager manager) {
        session.setProperty(MANAGER_PROPERTY, manager); // Прокидываем через property
        var config = new ConfigurationBuilder();
        config.clustering().cacheMode(CacheMode.LOCAL); // кэш живет в оперативке
        config.encoding().mediaType(MediaType.APPLICATION_OBJECT); // объекты хранятся как ссылки без сериализации
        config.memory().storage(StorageType.HEAP); // кэш живет в оперативке
        config.expiration().lifespan(-1).maxIdle(-1); // не удалять записи по таймеру
        config.statistics().enable();
        var region = config.build();

        var descriptors = session.getDescriptors().values().stream()
                .filter(descriptor -> !descriptor.isAggregateDescriptor() && !descriptor.isChildDescriptor())
                .toList(); 
        for (ClassDescriptor descriptor : descriptors) { // Для каждого класса создаем свой регион
            manager.defineConfiguration(descriptor.getJavaClassName(), region);
            descriptor.setIdentityMapClass(InfinispanIdentityMap.class);
        }
        session.getEventManager().addListener(new SessionEventAdapter() {
            @Override
            public void postLogin(SessionEvent event) {
                for (ClassDescriptor descriptor : descriptors) {
                    session.getIdentityMapAccessor().initializeIdentityMap(descriptor.getJavaClass());
                }
            }
        });
    }
}
