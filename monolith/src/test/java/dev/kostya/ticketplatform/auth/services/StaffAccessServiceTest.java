package dev.kostya.ticketplatform.auth.services;

import dev.kostya.ticketplatform.auth.repositories.RedisStaffAccessCache;
import dev.kostya.ticketplatform.common.enums.Role;
import dev.kostya.ticketplatform.common.enums.ScopedRole;
import dev.kostya.ticketplatform.common.security.AccessScope;
import dev.kostya.ticketplatform.common.security.StaffAccessSnapshot;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class StaffAccessServiceTest {

    @Mock
    private RedisStaffAccessCache accessCache;
    @Mock
    private StaffAccessDbLoader dbLoader;

    @InjectMocks
    private StaffAccessService staffAccessService;

    @Test
    void resolve_cacheHit_returnsCachedSnapshotWithoutDbLookup() {
        StaffAccessSnapshot cached = new StaffAccessSnapshot(
                10L, Role.ROLE_STAFF, true, List.of(new AccessScope(1L, null, ScopedRole.MANAGER))
        );
        when(accessCache.findByUserId(10L)).thenReturn(Optional.of(cached));

        StaffAccessSnapshot result = staffAccessService.resolve(10L);

        assertSame(cached, result);
        verifyNoInteractions(dbLoader);
        verify(accessCache, never()).save(any());
    }

    @Test
    void resolve_cacheMiss_loadsFromDbAndCaches() {
        StaffAccessSnapshot fromDb = new StaffAccessSnapshot(
                10L, Role.ROLE_STAFF, true, List.of(new AccessScope(1L, 2L, ScopedRole.CASHIER))
        );
        when(accessCache.findByUserId(10L)).thenReturn(Optional.empty());
        when(dbLoader.loadFromDb(10L)).thenReturn(fromDb);

        StaffAccessSnapshot result = staffAccessService.resolve(10L);

        assertSame(fromDb, result);
        verify(dbLoader).loadFromDb(10L);
        verify(accessCache).save(fromDb);
    }

    @Test
    void invalidate_evictsFromCache() {
        staffAccessService.invalidate(10L);

        verify(accessCache).evict(10L);
    }

    @Test
    void invalidate_swallowsRedisException() {
        doThrow(new RuntimeException("Redis down")).when(accessCache).evict(10L);

        assertDoesNotThrow(() -> staffAccessService.invalidate(10L));
    }

    @Test
    void invalidateAll_emptyOrNull_doesNothing() {
        staffAccessService.invalidateAll(null);
        staffAccessService.invalidateAll(List.of());

        verifyNoInteractions(accessCache);
    }

    @Test
    void invalidateAll_deduplicatesAndEvicts() {
        staffAccessService.invalidateAll(List.of(1L, 2L, 1L));

        verify(accessCache).evictAll(Set.of(1L, 2L));
    }

    @Test
    void invalidateAll_swallowsRedisException() {
        doThrow(new RuntimeException("Redis down")).when(accessCache).evictAll(Set.of(1L));

        assertDoesNotThrow(() -> staffAccessService.invalidateAll(List.of(1L)));
    }
}
