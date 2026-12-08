package dev.kostya.ticketplatform.common.config;

import org.springframework.amqp.core.*;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.json.JsonMapper;

@Configuration
@ConditionalOnProperty(name = "app.messaging.transport", havingValue = "rabbit")
@ConditionalOnClass(name = "org.springframework.amqp.rabbit.core.RabbitTemplate")
public class RabbitConfig {

    // Обменники ( основной TopicExchange и Dead Letter Exchange )
    public static final String EVENTS_EXCHANGE = "ticketplatform.events.exchange";
    public static final String DLX_EXCHANGE = "ticketplatform.events.dlx";

    // Ключи маршрутизации (Routing Keys)
    public static final String RK_INFRA_WILDCARD = "infrastructure.*";
    public static final String RK_INFRA_CITY_SYNCED = "infrastructure.city_synced";
    public static final String RK_INFRA_VENUE_SYNCED = "infrastructure.venue_synced";
    public static final String RK_INFRA_HALL_SYNCED = "infrastructure.hall_synced";
    public static final String RK_INFRA_DELETED = "infrastructure.deleted";
    public static final String RK_INFRA_RESTORED = "infrastructure.restored";

    public static final String RK_SESSION_UPDATED = "event.session.updated";

    public static final String RK_PAYMENT_REQUESTED = "payment.requested";
    public static final String RK_PAYMENT_REFUND_REQUESTED = "payment.refund_requested";
    public static final String RK_PAYMENT_COMPLETED = "payment.completed";
    public static final String RK_PAYMENT_REFUND_COMPLETED = "payment.refund_completed";

    public static final String RK_ORDER_PAID = "order.paid";

    // Рабочие очереди модулей-потребителей и их DLQ
    public static final String EVENT_INFRA_QUEUE = "ticketplatform.event.infrastructure.q";
    public static final String EVENT_INFRA_DLQ = "ticketplatform.event.infrastructure.dlq";

    public static final String AUTH_INFRA_QUEUE = "ticketplatform.auth.infrastructure.q";
    public static final String AUTH_INFRA_DLQ = "ticketplatform.auth.infrastructure.dlq";

    public static final String ORDER_SESSION_QUEUE = "ticketplatform.order.session-updated.q";
    public static final String ORDER_SESSION_DLQ = "ticketplatform.order.session-updated.dlq";

    public static final String WAITINGROOM_SESSION_QUEUE = "ticketplatform.waitingroom.session-updated.q";
    public static final String WAITINGROOM_SESSION_DLQ = "ticketplatform.waitingroom.session-updated.dlq";

    public static final String PAYMENT_REQUESTS_QUEUE = "ticketplatform.payment.requests.q";
    public static final String PAYMENT_REQUESTS_DLQ = "ticketplatform.payment.requests.dlq";

    public static final String ORDER_PAYMENT_RESULTS_QUEUE = "ticketplatform.order.payment-results.q";
    public static final String ORDER_PAYMENT_RESULTS_DLQ = "ticketplatform.order.payment-results.dlq";

    public static final String WAITINGROOM_ORDER_PAID_QUEUE = "ticketplatform.waitingroom.order-paid.q";
    public static final String WAITINGROOM_ORDER_PAID_DLQ = "ticketplatform.waitingroom.order-paid.dlq";

    @Bean
    public MessageConverter rabbitMessageConverter(JsonMapper jsonMapper) {
        return new JacksonJsonMessageConverter(
                jsonMapper,
                "dev.kostya.ticketplatform.common.events.infrastructure",
                "dev.kostya.ticketplatform.common.events.session",
                "dev.kostya.ticketplatform.common.events.payment",
                "dev.kostya.ticketplatform.common.events.order"
        );
    }

    @Bean
    public TopicExchange eventsExchange() {
        return ExchangeBuilder.topicExchange(EVENTS_EXCHANGE)
                .durable(true)
                .build();
    }

    @Bean
    public DirectExchange deadLetterExchange() {
        return ExchangeBuilder.directExchange(DLX_EXCHANGE)
                .durable(true)
                .build();
    }

    // Инфраструктура -> Модуль Event (все события infrastructure.* в одной FIFO-очереди)

    // Создаёт очередь синхронизации инфраструктуры для модуля event
    @Bean
    public Queue eventInfrastructureQueue() {
        return buildQueueWithDlq(EVENT_INFRA_QUEUE, EVENT_INFRA_DLQ);
    }

    // Создаёт карантинную очередь (DLQ) синхронизации инфраструктуры для модуля event
    @Bean
    public Queue eventInfrastructureDlq() {
        return QueueBuilder.durable(EVENT_INFRA_DLQ).build();
    }

    // Привязывает очередь модуля event ко всем событиям infrastructure.*
    @Bean
    public Binding eventInfrastructureBinding() {
        return BindingBuilder.bind(eventInfrastructureQueue())
                .to(eventsExchange())
                .with(RK_INFRA_WILDCARD);
    }

    // Привязывает DLQ модуля event к Dead Letter Exchange
    @Bean
    public Binding eventInfrastructureDlqBinding() {
        return buildDlqBinding(eventInfrastructureDlq(), EVENT_INFRA_DLQ);
    }

    // Инфраструктура -> Модуль Auth (только удаление и восстановление площадок)

    // Создаёт очередь событий удаления/восстановления инфраструктуры для модуля auth
    @Bean
    public Queue authInfrastructureQueue() {
        return buildQueueWithDlq(AUTH_INFRA_QUEUE, AUTH_INFRA_DLQ);
    }

    // Создаёт карантинную очередь (DLQ) для модуля auth
    @Bean
    public Queue authInfrastructureDlq() {
        return QueueBuilder.durable(AUTH_INFRA_DLQ).build();
    }

    // Привязывает очередь модуля auth к событию удаления инфраструктурной сущности
    @Bean
    public Binding authInfrastructureDeletedBinding() {
        return BindingBuilder.bind(authInfrastructureQueue())
                .to(eventsExchange())
                .with(RK_INFRA_DELETED);
    }

    // Привязывает очередь модуля auth к событию восстановления инфраструктурной сущности
    @Bean
    public Binding authInfrastructureRestoredBinding() {
        return BindingBuilder.bind(authInfrastructureQueue())
                .to(eventsExchange())
                .with(RK_INFRA_RESTORED);
    }

    // Привязывает DLQ модуля auth к Dead Letter Exchange
    @Bean
    public Binding authInfrastructureDlqBinding() {
        return buildDlqBinding(authInfrastructureDlq(), AUTH_INFRA_DLQ);
    }

    // =========================================================================
    // 3. Обновление сеанса -> Модули Order и WaitingRoom (Fan-out в 2 независимые очереди)
    // =========================================================================

    // Создаёт очередь обновлений сеансов для модуля order
    @Bean
    public Queue orderSessionQueue() {
        return buildQueueWithDlq(ORDER_SESSION_QUEUE, ORDER_SESSION_DLQ);
    }

    // Создаёт DLQ обновлений сеансов для модуля order
    @Bean
    public Queue orderSessionDlq() {
        return QueueBuilder.durable(ORDER_SESSION_DLQ).build();
    }

    // Привязывает очередь модуля order к ключу event.session.updated
    @Bean
    public Binding orderSessionBinding() {
        return BindingBuilder.bind(orderSessionQueue())
                .to(eventsExchange())
                .with(RK_SESSION_UPDATED);
    }

    // Привязывает DLQ модуля order к Dead Letter Exchange
    @Bean
    public Binding orderSessionDlqBinding() {
        return buildDlqBinding(orderSessionDlq(), ORDER_SESSION_DLQ);
    }

    // Создаёт очередь обновлений сеансов для модуля waitingroom
    @Bean
    public Queue waitingRoomSessionQueue() {
        return buildQueueWithDlq(WAITINGROOM_SESSION_QUEUE, WAITINGROOM_SESSION_DLQ);
    }

    // Создаёт DLQ обновлений сеансов для модуля waitingroom
    @Bean
    public Queue waitingRoomSessionDlq() {
        return QueueBuilder.durable(WAITINGROOM_SESSION_DLQ).build();
    }

    // Привязывает очередь модуля waitingroom к ключу event.session.updated
    @Bean
    public Binding waitingRoomSessionBinding() {
        return BindingBuilder.bind(waitingRoomSessionQueue())
                .to(eventsExchange())
                .with(RK_SESSION_UPDATED);
    }

    // Привязывает DLQ модуля waitingroom к Dead Letter Exchange
    @Bean
    public Binding waitingRoomSessionDlqBinding() {
        return buildDlqBinding(waitingRoomSessionDlq(), WAITINGROOM_SESSION_DLQ);
    }

    // =========================================================================
    // 4. Запросы на оплату и возврат -> Модуль Payment
    // =========================================================================

    // Создаёт очередь запросов на проведение платежей и возвратов для модуля payment
    @Bean
    public Queue paymentRequestsQueue() {
        return buildQueueWithDlq(PAYMENT_REQUESTS_QUEUE, PAYMENT_REQUESTS_DLQ);
    }

    // Создаёт DLQ запросов к платёжному модулю
    @Bean
    public Queue paymentRequestsDlq() {
        return QueueBuilder.durable(PAYMENT_REQUESTS_DLQ).build();
    }

    // Привязывает очередь модуля payment к запросам на списание средств
    @Bean
    public Binding paymentRequestedBinding() {
        return BindingBuilder.bind(paymentRequestsQueue())
                .to(eventsExchange())
                .with(RK_PAYMENT_REQUESTED);
    }

    // Привязывает очередь модуля payment к запросам на возврат средств
    @Bean
    public Binding paymentRefundRequestedBinding() {
        return BindingBuilder.bind(paymentRequestsQueue())
                .to(eventsExchange())
                .with(RK_PAYMENT_REFUND_REQUESTED);
    }

    // Привязывает DLQ модуля payment к Dead Letter Exchange
    @Bean
    public Binding paymentRequestsDlqBinding() {
        return buildDlqBinding(paymentRequestsDlq(), PAYMENT_REQUESTS_DLQ);
    }

    // =========================================================================
    // 5. Результаты оплаты и возврата -> Модуль Order
    // =========================================================================

    // Создаёт очередь результатов платежей и возвратов для модуля order
    @Bean
    public Queue orderPaymentResultsQueue() {
        return buildQueueWithDlq(ORDER_PAYMENT_RESULTS_QUEUE, ORDER_PAYMENT_RESULTS_DLQ);
    }

    // Создаёт DLQ результатов платежей и возвратов для модуля order
    @Bean
    public Queue orderPaymentResultsDlq() {
        return QueueBuilder.durable(ORDER_PAYMENT_RESULTS_DLQ).build();
    }

    // Привязывает очередь модуля order к событию завершения оплаты
    @Bean
    public Binding orderPaymentCompletedBinding() {
        return BindingBuilder.bind(orderPaymentResultsQueue())
                .to(eventsExchange())
                .with(RK_PAYMENT_COMPLETED);
    }

    // Привязывает очередь модуля order к событию завершения возврата
    @Bean
    public Binding orderRefundCompletedBinding() {
        return BindingBuilder.bind(orderPaymentResultsQueue())
                .to(eventsExchange())
                .with(RK_PAYMENT_REFUND_COMPLETED);
    }

    // Привязывает DLQ результатов оплаты к Dead Letter Exchange
    @Bean
    public Binding orderPaymentResultsDlqBinding() {
        return buildDlqBinding(orderPaymentResultsDlq(), ORDER_PAYMENT_RESULTS_DLQ);
    }

    // =========================================================================
    // 6. Успешная оплата заказа -> Модуль WaitingRoom (освобождение слота клиента)
    // =========================================================================

    // Создаёт очередь событий оплаченных заказов для модуля waitingroom
    @Bean
    public Queue waitingRoomOrderPaidQueue() {
        return buildQueueWithDlq(WAITINGROOM_ORDER_PAID_QUEUE, WAITINGROOM_ORDER_PAID_DLQ);
    }

    // Создаёт DLQ событий оплаченных заказов для модуля waitingroom
    @Bean
    public Queue waitingRoomOrderPaidDlq() {
        return QueueBuilder.durable(WAITINGROOM_ORDER_PAID_DLQ).build();
    }

    // Привязывает очередь модуля waitingroom к ключу order.paid
    @Bean
    public Binding waitingRoomOrderPaidBinding() {
        return BindingBuilder.bind(waitingRoomOrderPaidQueue())
                .to(eventsExchange())
                .with(RK_ORDER_PAID);
    }

    // Привязывает DLQ событий оплаченных заказов к Dead Letter Exchange
    @Bean
    public Binding waitingRoomOrderPaidDlqBinding() {
        return buildDlqBinding(waitingRoomOrderPaidDlq(), WAITINGROOM_ORDER_PAID_DLQ);
    }


    private Queue buildQueueWithDlq(String queueName, String dlqRoutingKey) {
        return QueueBuilder.durable(queueName)
                .deadLetterExchange(DLX_EXCHANGE)
                .deadLetterRoutingKey(dlqRoutingKey)
                .build();
    }

    private Binding buildDlqBinding(Queue dlq, String dlqRoutingKey) {
        return BindingBuilder.bind(dlq)
                .to(deadLetterExchange())
                .with(dlqRoutingKey);
    }
}
