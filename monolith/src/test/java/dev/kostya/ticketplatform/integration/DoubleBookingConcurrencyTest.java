package dev.kostya.ticketplatform.integration;

import dev.kostya.ticketplatform.common.enums.PaymentMethod;
import dev.kostya.ticketplatform.order.dto.request.CheckoutRequest;
import dev.kostya.ticketplatform.order.dto.request.SeatHoldRequest;
import dev.kostya.ticketplatform.order.dto.response.CheckoutAcceptedResponse;
import dev.kostya.ticketplatform.order.dto.response.CheckoutStatusResponse;
import dev.kostya.ticketplatform.order.entity.Ticket;
import dev.kostya.ticketplatform.order.enums.OrderStatus;
import dev.kostya.ticketplatform.order.enums.TicketStatus;
import dev.kostya.ticketplatform.order.services.OrderTransactionHelper;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.TestPropertySource;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

@Disabled("Payment вынесен в отдельный сервис — нужна тестовая заглушка для RabbitMQ")
@TestPropertySource(properties = {
        "booking.waiting-room.enabled=false"
})
class DoubleBookingConcurrencyTest extends AbstractIntegrationTest {

    @Autowired
    private OrderTransactionHelper orderTransactionHelper;

    // Проверяет, что при 10 конкурентных HTTP-запросах на одно место его удерживает и покупает ровно 1 клиент
    @Test
    void shouldAllowOnlyOneHoldAndOnePaidOrderUnderConcurrentHttpRequests() throws Exception {
        long sessionId = 7001L;
        Ticket ticket = seedOpenSessionWithTickets(sessionId, 1).getFirst();
        int threads = 10;

        RestClient client = restClient();
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch startGate = new CountDownLatch(1);

        AtomicInteger holdSuccessCount = new AtomicInteger();
        AtomicInteger holdConflictCount = new AtomicInteger();
        AtomicReference<Long> winnerUserId = new AtomicReference<>();
        AtomicReference<String> winnerToken = new AtomicReference<>();

        List<Future<?>> futures = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            long userId = 10_000L + i;
            String token = clientAccessToken(userId);
            futures.add(pool.submit(() -> {
                ready.countDown();
                startGate.await();
                try {
                    client.post()
                            .uri("/holds/sessions/{sessionId}", sessionId)
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                            .body(new SeatHoldRequest(Set.of(ticket.getId())))
                            .retrieve()
                            .toBodilessEntity();
                    holdSuccessCount.incrementAndGet();
                    winnerUserId.set(userId);
                    winnerToken.set(token);
                } catch (HttpClientErrorException ex) {
                    if (ex.getStatusCode() == HttpStatus.CONFLICT) {
                        holdConflictCount.incrementAndGet();
                    } else {
                        throw ex;
                    }
                }
                return null;
            }));
        }

        assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
        startGate.countDown();
        for (Future<?> future : futures) {
            future.get(10, TimeUnit.SECONDS);
        }
        pool.shutdown();

        assertThat(holdSuccessCount.get()).isEqualTo(1);
        assertThat(holdConflictCount.get()).isEqualTo(threads - 1);
        assertThat(winnerUserId.get()).isNotNull();

        CheckoutAcceptedResponse accepted = client.post()
                .uri("/orders/sessions/{sessionId}/checkout", sessionId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + winnerToken.get())
                .body(new CheckoutRequest(Set.of(ticket.getId()), PaymentMethod.CARD, false))
                .retrieve()
                .body(CheckoutAcceptedResponse.class);

        assertThat(accepted).isNotNull();
        assertThat(accepted.orderStatus()).isEqualTo(OrderStatus.PENDING_PAYMENT);

        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
            CheckoutStatusResponse status = client.get()
                    .uri("/orders/my/status/{orderNumber}", accepted.orderNumber())
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + winnerToken.get())
                    .retrieve()
                    .body(CheckoutStatusResponse.class);
            assertThat(status).isNotNull();
            assertThat(status.orderStatus()).isEqualTo(OrderStatus.PAID);
            assertThat(status.tickets()).hasSize(1);
        });

        Ticket updatedTicket = ticketRepository.findById(ticket.getId()).orElseThrow();
        assertThat(updatedTicket.getTicketStatus()).isEqualTo(TicketStatus.SOLD);
    }

    // Проверяет, что при одновременных DB-транзакциях чекаута на один билет проходит ровно 1 заказ
    @Test
    void shouldPreventDoubleBookingAtDatabaseLevelWhenCheckoutsRace() throws Exception {
        long sessionId = 7002L;
        Ticket ticket = seedOpenSessionWithTickets(sessionId, 1).getFirst();
        int threads = 5;

        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch startGate = new CountDownLatch(1);
        AtomicInteger successCount = new AtomicInteger();
        AtomicInteger failureCount = new AtomicInteger();

        List<Future<?>> futures = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            long userId = 20_000L + i;
            futures.add(pool.submit(() -> {
                ready.countDown();
                startGate.await();
                try {
                    orderTransactionHelper.createPendingOrder(
                            sessionId,
                            Set.of(ticket.getId()),
                            userId,
                            null,
                            PaymentMethod.CARD,
                            false
                    );
                    successCount.incrementAndGet();
                } catch (Exception ex) {
                    failureCount.incrementAndGet();
                }
                return null;
            }));
        }

        assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
        startGate.countDown();
        for (Future<?> future : futures) {
            future.get(10, TimeUnit.SECONDS);
        }
        pool.shutdown();

        assertThat(successCount.get()).isEqualTo(1);
        assertThat(failureCount.get()).isEqualTo(threads - 1);

        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
            Ticket updated = ticketRepository.findById(ticket.getId()).orElseThrow();
            assertThat(updated.getTicketStatus()).isEqualTo(TicketStatus.SOLD);
        });
    }
}