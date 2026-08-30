package com.taskmaster.common.cache;

import com.taskmaster.common.config.CacheConfig;
import com.taskmaster.event.TeamMembershipChangedEvent;
import com.taskmaster.event.TeamUpdatedEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Evicts cache entries synchronously (not @Async) so a concurrent request cannot repopulate a
 * soon-to-be-stale entry in the gap between publish and an async evict.
 */
@Component
@RequiredArgsConstructor
public class CacheInvalidationListener {

    private final CacheManager cacheManager;

    @EventListener
    public void onMembershipChanged(TeamMembershipChangedEvent event) {
        cache(CacheConfig.TEAM_MEMBERSHIP).evict(event.teamId() + ":" + event.userId());
    }

    @EventListener
    public void onTeamUpdated(TeamUpdatedEvent event) {
        cache(CacheConfig.TEAM_DETAILS).evict(event.teamId());
    }

    private Cache cache(String name) {
        Cache cache = cacheManager.getCache(name);
        if (cache == null) {
            throw new IllegalStateException("Unknown cache: " + name);
        }
        return cache;
    }
}
