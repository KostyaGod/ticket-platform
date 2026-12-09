package dev.kostya.ticketplatform.event.integration.services;

import dev.kostya.ticketplatform.common.dto.base.PageModel;
import dev.kostya.ticketplatform.event.integration.InfrastructureDataProvider;
import dev.kostya.ticketplatform.event.integration.dto.EventSessionSyncDto;
import dev.kostya.ticketplatform.event.repositories.EventSessionRepository;
import dev.kostya.ticketplatform.event.services.InfrastructureSnapshotService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.function.BiFunction;
import java.util.function.Consumer;

@Service
@RequiredArgsConstructor
public class IntegrationServiceImpl implements IntegrationService {
    private static final int BATCH_SIZE = 100;

    private final InfrastructureSnapshotService infrastructureService;
    private final InfrastructureDataProvider dataProvider;
    private final EventSessionRepository eventSessionRepository;

    @Override
    @Transactional
    public void synchronize() {
        synchronizeCities();
        synchronizeVenues();
        synchronizeHalls();
    }

    @Override
    public void synchronizeCities() {
        processPages(
                dataProvider::getCities,
                infrastructureService::saveAllCitiesByDto
        );
    }

    @Override
    public void synchronizeVenues() {
        processPages(
                dataProvider::getVenues,
                infrastructureService::saveAllVenuesByDto
        );
    }

    @Override
    public void synchronizeHalls() {
        processPages(
                dataProvider::getHalls,
                infrastructureService::saveAllHallsByDto
        );
    }

    @Transactional(readOnly = true)
    @Override
    public Optional<EventSessionSyncDto> getActiveSession(Long sessionId) {
        return eventSessionRepository.findActiveWithDetailsById(sessionId);
    }

    @Transactional(readOnly = true)
    @Override
    public List<EventSessionSyncDto> getActiveSessionsByIds(Collection<Long> sessionIds) {
        if (sessionIds == null || sessionIds.isEmpty()) {
            return List.of();
        }
        return eventSessionRepository.findAllActiveWithDetailsByIdIn(sessionIds);
    }

    private <T> void processPages(
            BiFunction<Integer, Integer, PageModel<T>> fetch,
            Consumer<List<T>> save
    ) {
        int page = 0;

        while (true) {
            PageModel<T> result = fetch.apply(page, BATCH_SIZE);

            save.accept(result.model());

            if (!result.pageMeta().hasNext()) {
                break;
            }

            page++;
        }
    }
}
