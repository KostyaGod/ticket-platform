package dev.kostya.ticketplatform.integration;

import dev.kostya.ticketplatform.common.enums.PaymentMethod;
import dev.kostya.ticketplatform.order.dto.request.CheckoutRequest;
import dev.kostya.ticketplatform.order.dto.request.SeatHoldRequest;
import dev.kostya.ticketplatform.order.dto.response.CheckoutAcceptedResponse;
import dev.kostya.ticketplatform.order.dto.response.CheckoutStatusResponse;
import dev.kostya.ticketplatform.order.dto.response.HoldStateResponse;
import dev.kostya.ticketplatform.order.dto.response.SessionSeatMapResponse;
import dev.kostya.ticketplatform.order.entity.Ticket;
import dev.kostya.ticketplatform.order.enums.OrderStatus;
import dev.kostya.ticketplatform.order.enums.SeatMapItemStatus;
import dev.kostya.ticketplatform.waitingroom.dto.response.WaitingRoomStatusResponse;
import dev.kostya.ticketplatform.waitingroom.enums.WaitingRoomStatus;
import dev.kostya.ticketplatform.waitingroom.jobs.WaitingRoomPromotionJob;
import dev.kostya.ticketplatform.waitingroom.security.QueueTokenFilter;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.TestPropertySource;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

@Disabled("Payment вынесен в отдельный сервис — нужна тестовая заглушка для RabbitMQ")
@TestPropertySource(properties = {
        "booking.waiting-room.enabled=true",
        "booking.waiting-room.max-active-per-session=1",
        "booking.waiting-room.promotion-interval-ms=600000"
})
class WaitingRoomBookingE2ETest extends AbstractIntegrationTest {

    @Autowired
    private WaitingRoomPromotionJob waitingRoomPromotionJob;

    // Проверяет сквозной поток: Waiting Room -> Seat Map -> Hold -> Checkout -> Payment -> OrderPaidEvent -> PromotionJob
    @Test
    void shouldCompleteFullWaitingRoomToPaymentAndPromotionFlow() {
        long sessionId = 8001L;
        List<Ticket> tickets = seedOpenSessionWithTickets(sessionId, 2);
        Long ticket1Id = tickets.get(0).getId();
        Long ticket2Id = tickets.get(1).getId();

        String client1Token = clientAccessToken(30_001L);
        String client2Token = clientAccessToken(30_002L);
        RestClient client = restClient();

        // 1. Клиент 1 входит в комнату ожидания и сразу допускается (свободен 1 из 1 слотов)
        WaitingRoomStatusResponse join1 = client.post()
                .uri("/waiting-room/sessions/{sessionId}/join", sessionId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + client1Token)
                .retrieve()
                .body(WaitingRoomStatusResponse.class);
        assertThat(join1).isNotNull();
        assertThat(join1.status()).isEqualTo(WaitingRoomStatus.ADMITTED);
        assertThat(join1.queueToken()).isNotBlank();
        String client1QueueToken = join1.queueToken();

        // 2. Клиент 2 входит в комнату ожидания и попадает в очередь на позицию 1
        WaitingRoomStatusResponse join2 = client.post()
                .uri("/waiting-room/sessions/{sessionId}/join", sessionId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + client2Token)
                .retrieve()
                .body(WaitingRoomStatusResponse.class);
        assertThat(join2).isNotNull();
        assertThat(join2.status()).isEqualTo(WaitingRoomStatus.QUEUED);
        assertThat(join2.position()).isEqualTo(1L);
        assertThat(join2.queueToken()).isNull();

        // 3. QueueTokenFilter блокирует попытку Клиента 2 открыть схему зала без X-Queue-Token
        assertThatThrownBy(() -> client.get()
                .uri("/tickets/sessions/{sessionId}/seat-map", sessionId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + client2Token)
                .retrieve()
                .toBodilessEntity())
                .isInstanceOf(HttpClientErrorException.class)
                .satisfies(ex -> assertThat(((HttpClientErrorException) ex).getStatusCode())
                        .isEqualTo(HttpStatus.FORBIDDEN));

        // 4. Клиент 1 открывает схему зала с валидным X-Queue-Token
        SessionSeatMapResponse seatMap1 = client.get()
                .uri("/tickets/sessions/{sessionId}/seat-map", sessionId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + client1Token)
                .header(QueueTokenFilter.QUEUE_TOKEN_HEADER, client1QueueToken)
                .retrieve()
                .body(SessionSeatMapResponse.class);
        assertThat(seatMap1).isNotNull();
        assertThat(seatMap1.seats()).hasSize(2);

        // 5. Клиент 1 удерживает первый билет
        HoldStateResponse hold1 = client.post()
                .uri("/holds/sessions/{sessionId}", sessionId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + client1Token)
                .header(QueueTokenFilter.QUEUE_TOKEN_HEADER, client1QueueToken)
                .body(new SeatHoldRequest(Set.of(ticket1Id)))
                .retrieve()
                .body(HoldStateResponse.class);
        assertThat(hold1).isNotNull();
        assertThat(hold1.heldTicketIds()).containsExactly(ticket1Id);

        // 6. Клиент 1 запускает асинхронный checkout (202 Accepted)
        CheckoutAcceptedResponse accepted = client.post()
                .uri("/orders/sessions/{sessionId}/checkout", sessionId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + client1Token)
                .header(QueueTokenFilter.QUEUE_TOKEN_HEADER, client1QueueToken)
                .body(new CheckoutRequest(Set.of(ticket1Id), PaymentMethod.CARD, false))
                .retrieve()
                .body(CheckoutAcceptedResponse.class);
        assertThat(accepted).isNotNull();
        assertThat(accepted.orderStatus()).isEqualTo(OrderStatus.PENDING_PAYMENT);

        // 7. Ждём прохождения оплаты через RabbitMQ (Order -> Payment -> Order)
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
            CheckoutStatusResponse status = client.get()
                    .uri("/orders/my/status/{orderNumber}", accepted.orderNumber())
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + client1Token)
                    .retrieve()
                    .body(CheckoutStatusResponse.class);
            assertThat(status).isNotNull();
            assertThat(status.orderStatus()).isEqualTo(OrderStatus.PAID);
            assertThat(status.tickets()).hasSize(1);
        });

        // 8. Ждём освобождения слота Клиента 1 по событию OrderPaidEvent через RabbitMQ
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
            WaitingRoomStatusResponse roomStatus1 = client.get()
                    .uri("/waiting-room/sessions/{sessionId}/status", sessionId)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + client1Token)
                    .retrieve()
                    .body(WaitingRoomStatusResponse.class);
            assertThat(roomStatus1).isNotNull();
            assertThat(roomStatus1.status()).isEqualTo(WaitingRoomStatus.NOT_IN_ROOM);
        });

        // 9. Запускаем PromotionJob и проверяем, что Клиент 2 допущен и видит актуальную карту мест
        waitingRoomPromotionJob.promoteActiveSessions();

        WaitingRoomStatusResponse promotedStatus2 = client.get()
                .uri("/waiting-room/sessions/{sessionId}/status", sessionId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + client2Token)
                .retrieve()
                .body(WaitingRoomStatusResponse.class);
        assertThat(promotedStatus2).isNotNull();
        assertThat(promotedStatus2.status()).isEqualTo(WaitingRoomStatus.ADMITTED);
        assertThat(promotedStatus2.queueToken()).isNotBlank();

        SessionSeatMapResponse seatMap2 = client.get()
                .uri("/tickets/sessions/{sessionId}/seat-map", sessionId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + client2Token)
                .header(QueueTokenFilter.QUEUE_TOKEN_HEADER, promotedStatus2.queueToken())
                .retrieve()
                .body(SessionSeatMapResponse.class);
        assertThat(seatMap2).isNotNull();
        assertThat(seatMap2.seats())
                .filteredOn(s -> s.ticketId().equals(ticket1Id))
                .singleElement()
                .extracting("status")
                .isEqualTo(SeatMapItemStatus.SOLD);
        assertThat(seatMap2.seats())
                .filteredOn(s -> s.ticketId().equals(ticket2Id))
                .singleElement()
                .extracting("status")
                .isEqualTo(SeatMapItemStatus.AVAILABLE);
    }
}