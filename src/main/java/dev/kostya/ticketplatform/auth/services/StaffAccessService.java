package dev.kostya.ticketplatform.auth.services;

import dev.kostya.ticketplatform.auth.repositories.RedisStaffAccessCache;
import dev.kostya.ticketplatform.common.security.StaffAccessSnapshot;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.Collection;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
public class StaffAccessService {
    private final RedisStaffAccessCache accessCache;
    private final StaffAccessDbLoader dbLoader;

    /**
     * Читает права из Redis, при промахе грузит из БД и кэширует
     */
    public StaffAccessSnapshot resolve(Long userId) {
        return accessCache.findByUserId( userId )
                .orElseGet(() -> loadAndCache( userId ));
    }

    public StaffAccessSnapshot loadAndCache(Long userId) {
        StaffAccessSnapshot snapshot = dbLoader.loadFromDb( userId );
        accessCache.save( snapshot );
        return snapshot;
    }

    public void invalidate(Long userId) {
        tryInvalidate(() -> accessCache.evict( userId ));
    }

    public void invalidateAll(Collection<Long> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return;
        }
        Set<Long> copy = Set.copyOf(userIds);
        tryInvalidate(() -> accessCache.evictAll( copy ));
    }

    private void tryInvalidate(Runnable action) {
        try {
            action.run();
        } catch (Exception ex) {
            log.warn("Failed to invalidate staff access cache: {}",
                    ex.getMessage(), ex);
        }
    }

    /**
     * @deprecated
     */
     @Deprecated
    public void invalidateAfterCommit(Long userId) {
        runAfterCommit(() -> accessCache.evict( userId ));
    }

    /**
     * @deprecated
     */
    @Deprecated
    public void invalidateAllAfterCommit(Collection<Long> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return;
        }
        Set<Long> copy = Set.copyOf(userIds);
        runAfterCommit(() -> accessCache.evictAll( copy ));
    }

    /**
     * @deprecated
     * Откладывает очистку Redis до момента, пока изменения точно не зафиксированы в PostgreSQL
     */
    @Deprecated
    private void runAfterCommit(Runnable action) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    try {
                        action.run();
                    } catch (Exception ex) {
                        log.warn("Failed to invalidate staff access cache: {}",
                                ex.getMessage(), ex);
                    }
                }
            });
        } else {
            action.run();
        }
    }
}
