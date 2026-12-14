package ru.itmo.is.persistence;

import java.util.AbstractMap;
import java.util.AbstractSet;
import java.util.Iterator;
import java.util.Set;
import java.util.function.Function;
import org.eclipse.persistence.internal.identitymaps.CacheKey;
import org.infinispan.Cache;

final class InfinispanCacheKeys extends AbstractMap<Object, CacheKey> {

    private final Cache<Object, StoredKey> cache;

    InfinispanCacheKeys(Cache<Object, StoredKey> cache) {
        this.cache = cache;
    }

    @Override
    public CacheKey get(Object key) {
        return unwrap(cache.get(key));
    }

    @Override
    public CacheKey put(Object key, CacheKey value) {
        return unwrap(cache.put(key, new StoredKey(value)));
    }

    @Override
    public CacheKey putIfAbsent(Object key, CacheKey value) {
        return unwrap(cache.putIfAbsent(key, new StoredKey(value)));
    }

    @Override
    public CacheKey computeIfAbsent(Object key, Function<? super Object, ? extends CacheKey> create) {
        return unwrap(cache.computeIfAbsent(key, missingKey -> {
            CacheKey value = create.apply(missingKey);
            return value == null ? null : new StoredKey(value);
        }));
    }

    @Override
    public CacheKey remove(Object key) {
        return unwrap(cache.remove(key));
    }

    @Override
    public int size() {
        return cache.size();
    }

    @Override
    public Set<Entry<Object, CacheKey>> entrySet() {
        return new AbstractSet<>() {
            @Override
            public Iterator<Entry<Object, CacheKey>> iterator() {
                var iterator = cache.entrySet().iterator();
                return new Iterator<>() {
                    public boolean hasNext() {
                        return iterator.hasNext();
                    }

                    public Entry<Object, CacheKey> next() {
                        var entry = iterator.next();
                        return new SimpleImmutableEntry<>(entry.getKey(), entry.getValue().value);
                    }
                };
            }

            @Override
            public int size() {
                return cache.size();
            }
        };
    }

    private static CacheKey unwrap(StoredKey stored) {
        return stored == null ? null : stored.value;
    }

    // Infinispan compares values during conditional writes. CacheKey.equals(null) throws.
    static final class StoredKey {
        final CacheKey value;

        StoredKey(CacheKey value) {
            this.value = value;
        }
    }
}
