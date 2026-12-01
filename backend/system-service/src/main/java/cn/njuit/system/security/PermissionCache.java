package cn.njuit.system.security;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import org.springframework.stereotype.Component;

/**
 * 权限缓存：按用户缓存「角色 + 权限编码」，TTL 300 秒（AC-21 权限变更 5 分钟内生效）。
 *
 * <p>实现来源：T042。缓存只做读加速，权限真值来自 sys_role_permission；过期后重新加载。
 */
@Component
public class PermissionCache {

    private static final Duration TTL = Duration.ofSeconds(300);

    private final Map<Long, Entry> cache = new ConcurrentHashMap<>();
    private volatile Clock clock = Clock.systemUTC();

    /** 取缓存，未命中或过期则用 loader 重载。 */
    public Entry get(long userId, Supplier<Entry> loader) {
        Instant now = clock.instant();
        Entry current = cache.get(userId);
        if (current != null && current.getExpiresAt().isAfter(now)) {
            return current;
        }
        Entry loaded = loader.get();
        Entry entry = new Entry(loaded.getRoles(), loaded.getPermissions(), now.plus(TTL));
        cache.put(userId, entry);
        return entry;
    }

    public void evict(long userId) {
        cache.remove(userId);
    }

    public void evictAll() {
        cache.clear();
    }

    public void setClock(Clock clock) {
        this.clock = clock;
        cache.clear();
    }

    /** 缓存项：角色编码 + 权限编码。 */
    public static class Entry {

        private final List<String> roles;
        private final List<String> permissions;
        private final Instant expiresAt;

        public Entry(List<String> roles, List<String> permissions, Instant expiresAt) {
            this.roles = roles == null ? Collections.<String>emptyList() : new ArrayList<>(roles);
            this.permissions = permissions == null
                    ? Collections.<String>emptyList() : new ArrayList<>(permissions);
            this.expiresAt = expiresAt;
        }

        public List<String> getRoles() {
            return Collections.unmodifiableList(roles);
        }

        public List<String> getPermissions() {
            return Collections.unmodifiableList(permissions);
        }

        public Instant getExpiresAt() {
            return expiresAt;
        }
    }
}
