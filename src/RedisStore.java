import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Thread-safe in-memory key-value store with passive TTL expiration.
 */
public final class RedisStore {
    private record Entry(String value, long expiresAtMillis) {
        boolean isExpired(long now) {
            return expiresAtMillis > 0 && now >= expiresAtMillis;
        }
    }

    private final ConcurrentHashMap<String, Entry> map = new ConcurrentHashMap<>();

    public void set(String key, String value, long ttlMillis) {
        long expiresAt = ttlMillis > 0 ? System.currentTimeMillis() + ttlMillis : 0L;
        map.put(key, new Entry(value, expiresAt));
    }

    public String get(String key) {
        Entry entry = map.get(key);
        if (entry == null) return null;
        if (entry.isExpired(System.currentTimeMillis())) {
            map.remove(key, entry);
            return null;
        }
        return entry.value();
    }

    public long del(List<String> keys) {
        long removed = 0;
        for (String key : keys) {
            if (map.remove(key) != null) removed++;
        }
        return removed;
    }

    public long exists(List<String> keys) {
        long count = 0;
        for (String key : keys) {
            if (get(key) != null) count++;
        }
        return count;
    }

    public long ttlSeconds(String key) {
        Entry entry = map.get(key);
        if (entry == null) return -2;
        if (entry.expiresAtMillis() == 0) return -1;
        long remaining = entry.expiresAtMillis() - System.currentTimeMillis();
        if (remaining <= 0) {
            map.remove(key, entry);
            return -2;
        }
        return Math.max(0, remaining / 1000);
    }

    public List<String> keys() {
        long now = System.currentTimeMillis();
        List<String> result = new ArrayList<>();
        for (Map.Entry<String, Entry> e : map.entrySet()) {
            if (e.getValue().isExpired(now)) {
                map.remove(e.getKey(), e.getValue());
            } else {
                result.add(e.getKey());
            }
        }
        return result;
    }
}
