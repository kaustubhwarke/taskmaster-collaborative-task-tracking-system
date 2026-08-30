package com.taskmaster.common.config;

import com.github.benmanes.caffeine.cache.Caffeine;
import java.time.Duration;
import java.util.List;
import org.springframework.cache.CacheManager;
import org.springframework.cache.caffeine.CaffeineCache;
import org.springframework.cache.support.SimpleCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Caffeine-backed cache manager. Cache names/TTLs are deliberately per-cache (not one global
 * spec) because hit-rate/volatility differ: authorization lookups can tolerate a few minutes of
 * staleness, task snapshots cannot. Task LISTS/search/notifications are never cached here — see
 * IMPLEMENTATION_PLAN.md / LLD.md for the rationale.
 */
@Configuration
public class CacheConfig {

    public static final String USER_PROFILES = "userProfiles";
    public static final String TEAM_MEMBERSHIP = "teamMembership";
    public static final String TEAM_DETAILS = "teamDetails";
    public static final String TASK_BY_ID = "taskById";

    @Bean
    public CacheManager cacheManager() {
        SimpleCacheManager manager = new SimpleCacheManager();
        manager.setCaches(List.of(
                buildCache(USER_PROFILES, Duration.ofMinutes(10), 10_000),
                buildCache(TEAM_MEMBERSHIP, Duration.ofMinutes(5), 50_000),
                buildCache(TEAM_DETAILS, Duration.ofMinutes(15), 5_000),
                buildCache(TASK_BY_ID, Duration.ofMinutes(2), 20_000)
        ));
        return manager;
    }

    private CaffeineCache buildCache(String name, Duration ttl, long maxSize) {
        return new CaffeineCache(name, Caffeine.newBuilder()
                .expireAfterWrite(ttl)
                .maximumSize(maxSize)
                .recordStats()
                .build());
    }
}
