package dev.kostya.ticketplatform.integration;

import dev.kostya.ticketplatform.auth.services.JwtService;
import dev.kostya.ticketplatform.common.enums.Role;
import dev.kostya.ticketplatform.common.security.UserPrincipal;
import dev.kostya.ticketplatform.order.entity.OrderSessionSnapshot;
import dev.kostya.ticketplatform.order.entity.Ticket;
import dev.kostya.ticketplatform.order.enums.TicketStatus;
import dev.kostya.ticketplatform.order.repositories.SessionSnapshotRepository;
import dev.kostya.ticketplatform.order.repositories.TicketRepository;
import org.junit.jupiter.api.Disabled;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.client.RestClient;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.rabbitmq.RabbitMQContainer;
import org.testcontainers.utility.DockerImageName;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Disabled("Payment вынесен в отдельный сервис — нужна тестовая заглушка для RabbitMQ")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
public abstract class AbstractIntegrationTest {

    protected static final PostgreSQLContainer POSTGRES =
            new PostgreSQLContainer(DockerImageName.parse("postgres:16-alpine"))
                    .withDatabaseName("ticket_platform_test")
                    .withUsername("postgres")
                    .withPassword("postgres");

    @SuppressWarnings("resource")
    protected static final GenericContainer<?> REDIS =
            new GenericContainer<>(DockerImageName.parse("redis:7-alpine"))
                    .withExposedPorts(6379)
                    .withCommand("redis-server", "--notify-keyspace-events", "Ex");

    protected static final RabbitMQContainer RABBITMQ =
            new RabbitMQContainer(DockerImageName.parse("rabbitmq:4-management-alpine"));

    static {
        POSTGRES.start();
        REDIS.start();
        RABBITMQ.start();
    }

    @LocalServerPort
    protected int port;

    @Autowired
    protected JwtService jwtService;

    @Autowired
    protected SessionSnapshotRepository sessionSnapshotRepository;

    @Autowired
    protected TicketRepository ticketRepository;

    // Подставляет параметры запущенных Testcontainers и включает RabbitMQ-транспорт
    @DynamicPropertySource
    static void registerContainerProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);

        registry.add("spring.data.redis.host", REDIS::getHost);
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));

        registry.add("spring.rabbitmq.host", RABBITMQ::getHost);
        registry.add("spring.rabbitmq.port", RABBITMQ::getAmqpPort);
        registry.add("spring.rabbitmq.username", RABBITMQ::getAdminUsername);
        registry.add("spring.rabbitmq.password", RABBITMQ::getAdminPassword);

        registry.add("app.messaging.transport", () -> "rabbit");
    }

    protected RestClient restClient() {
        return RestClient.builder()
                .baseUrl("http://localhost:" + port)
                .build();
    }

    protected String clientAccessToken(Long userId) {
        UserPrincipal principal = new UserPrincipal(userId, Role.ROLE_CLIENT);
        return jwtService.generateAccessToken(principal, UUID.randomUUID());
    }

    protected List<Ticket> seedOpenSessionWithTickets(Long sessionId, int ticketCount) {
        Instant now = Instant.now();
        OrderSessionSnapshot snapshot = new OrderSessionSnapshot();
        snapshot.setId(sessionId);
        snapshot.setOrganizationId(1L);
        snapshot.setVenueId(10L);
        snapshot.setEventName("Test Movie");
        snapshot.setVenueName("Test Cinema");
        snapshot.setHallName("Hall 1");
        snapshot.setScheduled(true);
        snapshot.setSalesStartAt(now.minusSeconds(3600));
        snapshot.setSalesEndAt(now.plusSeconds(7200));
        snapshot.setStartAt(now.plusSeconds(10800));
        snapshot.setSyncedAt(now);
        sessionSnapshotRepository.saveAndFlush(snapshot);

        List<Ticket> tickets = new ArrayList<>(ticketCount);
        for (int i = 1; i <= ticketCount; i++) {
            Ticket ticket = new Ticket();
            ticket.setEventSessionId(sessionId);
            ticket.setSeatId(sessionId * 1000L + i);
            ticket.setRowNumber(1);
            ticket.setSeatNumber(i);
            ticket.setSeatType("STANDARD");
            ticket.setPrice(new BigDecimal("500.00"));
            ticket.setTicketStatus(TicketStatus.AVAILABLE);
            tickets.add(ticket);
        }
        return ticketRepository.saveAllAndFlush(tickets);
    }
}