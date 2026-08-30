package com.taskmaster.common.cache;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.taskmaster.common.config.CacheConfig;
import com.taskmaster.event.TeamMembershipChangedEvent;
import com.taskmaster.event.TeamUpdatedEvent;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;

class CacheInvalidationListenerTest {

    @Test
    void onMembershipChanged_evictsCompositeKey() {
        CacheManager cacheManager = mock(CacheManager.class);
        Cache cache = mock(Cache.class);
        when(cacheManager.getCache(CacheConfig.TEAM_MEMBERSHIP)).thenReturn(cache);
        CacheInvalidationListener listener = new CacheInvalidationListener(cacheManager);

        UUID teamId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        listener.onMembershipChanged(new TeamMembershipChangedEvent(teamId, userId));

        verify(cache).evict(teamId + ":" + userId);
    }

    @Test
    void onTeamUpdated_evictsTeamDetailsByTeamId() {
        CacheManager cacheManager = mock(CacheManager.class);
        Cache cache = mock(Cache.class);
        when(cacheManager.getCache(CacheConfig.TEAM_DETAILS)).thenReturn(cache);
        CacheInvalidationListener listener = new CacheInvalidationListener(cacheManager);

        UUID teamId = UUID.randomUUID();
        listener.onTeamUpdated(new TeamUpdatedEvent(teamId));

        verify(cache).evict(teamId);
    }

    @Test
    void missingCache_throwsIllegalState() {
        CacheManager cacheManager = mock(CacheManager.class);
        when(cacheManager.getCache(CacheConfig.TEAM_MEMBERSHIP)).thenReturn(null);
        CacheInvalidationListener listener = new CacheInvalidationListener(cacheManager);

        org.assertj.core.api.Assertions.assertThatThrownBy(() ->
                        listener.onMembershipChanged(new TeamMembershipChangedEvent(UUID.randomUUID(), UUID.randomUUID())))
                .isInstanceOf(IllegalStateException.class);
    }
}
