package dev.kostya.ticketplatform.waitingroom.events;

import dev.kostya.ticketplatform.common.events.order.OrderPaidEvent;
import dev.kostya.ticketplatform.waitingroom.config.WaitingRoomProperties;
import dev.kostya.ticketplatform.waitingroom.repositories.WaitingRoomRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SpringWaitingRoomOrderEventListenerTest {

    @Spy
    private WaitingRoomProperties properties = new WaitingRoomProperties();
    @Mock
    private WaitingRoomRepository waitingRoomRepository;

    @InjectMocks
    private SpringWaitingRoomOrderEventListener listener;

    @BeforeEach
    void setUp() {
        properties.setEnabled(true);
    }

    @Test
    void onOrderPaid_clientOrder_releasesActiveSlot() {
        listener.onOrderPaid(OrderPaidEvent.of(100L, 10L, 5L, null));

        verify(waitingRoomRepository).releaseActiveSlot(10L, 5L);
    }

    @Test
    void onOrderPaid_cashierOrder_keepsCashierSlotActive() {
        listener.onOrderPaid(OrderPaidEvent.of(100L, 10L, 5L, 77L));

        verifyNoInteractions(waitingRoomRepository);
    }

    @Test
    void onOrderPaid_whenDisabled_doesNothing() {
        properties.setEnabled(false);

        listener.onOrderPaid(OrderPaidEvent.of(100L, 10L, 5L, null));

        verifyNoInteractions(waitingRoomRepository);
    }

    @Test
    void onOrderPaid_redisFailure_isSwallowed() {
        doThrow(new RuntimeException("Redis down"))
                .when(waitingRoomRepository).releaseActiveSlot(10L, 5L);

        assertDoesNotThrow(() -> listener.onOrderPaid(OrderPaidEvent.of(100L, 10L, 5L, null)));
    }
}