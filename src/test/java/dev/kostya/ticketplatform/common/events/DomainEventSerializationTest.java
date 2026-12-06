package dev.kostya.ticketplatform.common.events;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import dev.kostya.ticketplatform.common.enums.EventSessionStatus;
import dev.kostya.ticketplatform.common.enums.PaymentMethod;
import dev.kostya.ticketplatform.common.events.infrastructure.*;
import dev.kostya.ticketplatform.common.events.order.OrderPaidEvent;
import dev.kostya.ticketplatform.common.events.payment.PaymentCompletedEvent;
import dev.kostya.ticketplatform.common.events.payment.PaymentRequestedEvent;
import dev.kostya.ticketplatform.common.events.payment.RefundCompletedEvent;
import dev.kostya.ticketplatform.common.events.payment.RefundRequestedEvent;
import dev.kostya.ticketplatform.common.events.session.EventSessionUpdatedEvent;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

public class DomainEventSerializationTest {
    private static ObjectMapper OBJECT_MAPPER  = new ObjectMapper()
            .findAndRegisterModules()
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

    @ParameterizedTest(name = "[{index}] {0}")
    @MethodSource("domainEventsProvider")
    void shouldSerializeAndDeserializeDomainEvent(DomainEvent originalEvent) throws Exception {
        String json = OBJECT_MAPPER.writeValueAsString(originalEvent);

        assertThat(json)
                .isNotBlank()
                .contains(originalEvent.eventId().toString())
                .doesNotContain("openableForSales");

        DomainEvent deserialized = OBJECT_MAPPER.readValue(json, originalEvent.getClass());

        assertThat(deserialized)
                .isNotNull()
                .isEqualTo(originalEvent);
        assertThat(deserialized.eventId()).isEqualTo(originalEvent.eventId());
        assertThat(deserialized.occurredAt()).isEqualTo(originalEvent.occurredAt());
    }

    // Формирует набор всех типов доменных событий платформы для проверки контракта
    private static Stream<DomainEvent> domainEventsProvider() {
        Instant baseTime = Instant.parse("2026-04-01T12:00:00Z");

        return Stream.of(
                CitySyncedEvent.of(1L, "Москва"),
                VenueSyncedEvent.of(10L, 1L, 100L, "Кинотеатр Октябрь"),
                HallSyncedEvent.of(20L, 10L, "Зал IMAX 1"),
                InfrastructureEntityDeletedEvent.of(
                        InfrastructureEntityType.VENUE, 10L, UUID.randomUUID()
                ),
                InfrastructureEntityRestoredEvent.of(
                        InfrastructureEntityType.HALL, 20L, UUID.randomUUID()
                ),
                EventSessionUpdatedEvent.of(
                        50L,
                        100L,
                        10L,
                        "Дюна: Часть вторая",
                        "Кинотеатр Октябрь",
                        "Зал IMAX 1",
                        EventSessionStatus.SCHEDULED,
                        false,
                        baseTime,
                        baseTime.plusSeconds(7200),
                        baseTime.plusSeconds(7500)
                ),
                PaymentRequestedEvent.of(
                        500L,
                        "ORD-20260401-1A2B3C4D",
                        new BigDecimal("1500.00"),
                        PaymentMethod.CARD,
                        false
                ),
                PaymentCompletedEvent.succeeded(500L, 900L),
                PaymentCompletedEvent.failure(500L, 901L, "Card declined by issuer"),
                RefundRequestedEvent.of(
                        500L,
                        List.of(1001L, 1002L),
                        new BigDecimal("750.00")
                ),
                RefundCompletedEvent.succeeded(
                        UUID.randomUUID(),
                        500L,
                        List.of(1001L, 1002L),
                        new BigDecimal("750.00")
                ),
                RefundCompletedEvent.failed(
                        UUID.randomUUID(),
                        500L,
                        List.of(1001L),
                        new BigDecimal("375.00"),
                        "Gateway timeout"
                ),
                OrderPaidEvent.of(500L, 50L, 42L, null)
        );
    }
}
