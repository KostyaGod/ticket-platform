package dev.kostya.ticketplatform.order.controllers;

import dev.kostya.ticketplatform.common.security.UserPrincipal;
import dev.kostya.ticketplatform.common.dto.base.PageModel;
import dev.kostya.ticketplatform.common.dto.response.ErrorResponse;
import dev.kostya.ticketplatform.order.dto.request.CashierCheckoutRequest;
import dev.kostya.ticketplatform.order.dto.request.CheckoutRequest;
import dev.kostya.ticketplatform.order.dto.request.OrderFilter;
import dev.kostya.ticketplatform.order.dto.response.*;
import dev.kostya.ticketplatform.order.enums.ClientTicketFilter;
import dev.kostya.ticketplatform.order.services.OrderService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@Tag(name = "Заказы и билеты", description = "Покупка билетов, личный кабинет клиента, касса и возвраты")
@RestController
@RequestMapping("/orders")
@RequiredArgsConstructor
public class OrderController {

    private final OrderService orderService;

    // ==================== КЛИЕНТСКАЯ ВИТРИНА ====================

    @Operation(
            summary = "Запуск оформления и оплаты билетов клиентом",
            description = "Резервирует удержанные в Redis места и асинхронно запускает оплату (кроме CASH). Статус проверяйте через GET /orders/my/status/{orderNumber}"
    )
    @ApiResponses({
            @ApiResponse(responseCode = "202", description = "Заказ создан (PENDING_PAYMENT) и передан на оплату"),
            @ApiResponse(responseCode = "400", description = "Запрещённый способ оплаты, закрытые продажи или ошибка валидации",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "Нет доступа в комнату выбора мест",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "Удержание истекло или место изменило статус",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasRole('CLIENT')")
    @PostMapping("/sessions/{sessionId}/checkout")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public CheckoutAcceptedResponse checkout(
            @PathVariable Long sessionId,
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody CheckoutRequest request
    ) {
        return orderService.checkout(sessionId, principal.getId(), principal.getRole(), request);
    }

    @Operation(
            summary = "Проверка статуса оплаты заказа клиента",
            description = "Используется клиентом для поллинга результата оплаты по orderNumber. При статусе PAID возвращает список QR-билетов"
    )
    @PreAuthorize("hasRole('CLIENT')")
    @GetMapping("/my/status/{orderNumber}")
    @ResponseStatus(HttpStatus.OK)
    public CheckoutStatusResponse getMyCheckoutStatus(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable String orderNumber
    ) {
        return orderService.getCheckoutStatus(principal.getId(), orderNumber);
    }

    @Operation(
            summary = "Список билетов текущего клиента",
            description = "Возвращает отдельные билеты с QR-кодами без привязки к заказам. Поддерживает вкладки UPCOMING, PAST, REFUNDED, ALL"
    )
    @PreAuthorize("hasRole('CLIENT')")
    @GetMapping("/my/tickets")
    @ResponseStatus(HttpStatus.OK)
    public PageModel<TicketResponse> getMyTickets(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(defaultValue = "UPCOMING") ClientTicketFilter filter,
            @PageableDefault(size = 20) Pageable pageable
    ) {
        return orderService.getMyTickets(principal.getId(), filter, pageable);
    }

    @Operation(
            summary = "Статус одного билета клиента",
            description = "Точечная проверка статуса билета (в том числе поллинг перехода REFUND_PENDING -> REFUNDED / ACTIVE)"
    )
    @PreAuthorize("hasRole('CLIENT')")
    @GetMapping("/my/tickets/{itemId}")
    @ResponseStatus(HttpStatus.OK)
    public TicketResponse getMyTicketById(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long itemId
    ) {
        return orderService.getMyTicketById(principal.getId(), itemId);
    }

    @Operation(
            summary = "Запрос на возврат конкретного билета клиентом",
            description = "Переводит билет в REFUND_PENDING и асинхронно запускает возврат. Доступно только до начала сеанса"
    )
    @ApiResponses({
            @ApiResponse(responseCode = "202", description = "Запрос на возврат принят (REFUND_PENDING)"),
            @ApiResponse(responseCode = "400", description = "Сеанс уже начался",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "Билет не найден среди покупок клиента",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "Билет уже находится в возврате или неактивен",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasRole('CLIENT')")
    @PostMapping("/my/tickets/{itemId}/refund")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public TicketResponse refundMyTicket(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long itemId
    ) {
        return orderService.refundMyTicket(principal.getId(), itemId);
    }


    // ==================== КАССА И БЭК-ОФИС ====================

    @Operation(
            summary = "Запуск оформления заказа кассиром",
            description = "Резервирует удержанные кассиром места и асинхронно запускает оплату (включая CASH). Статус проверяйте через GET /orders/{orderId}"
    )
    @PreAuthorize("hasRole('CASHIER')")
    @PostMapping("/sessions/{sessionId}/cashier/checkout")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public OrderDetailsResponse cashierCheckout(
            @PathVariable Long sessionId,
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody CashierCheckoutRequest request
    ) {
        return orderService.cashierCheckout(sessionId, principal.getId(), principal.getRole(), request);
    }

    @Operation(
            summary = "Поиск заказов (бэк-офис)",
            description = "Пагинированный реестр заказов с фильтрацией по номеру, клиенту, кассиру, статусу и дате создания"
    )
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER', 'CASHIER')")
    @GetMapping
    @ResponseStatus(HttpStatus.OK)
    public PageModel<OrderSummaryResponse> searchOrders(
            @ModelAttribute OrderFilter filter,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        return orderService.searchOrders(filter, pageable);
    }

    @Operation(
            summary = "Детальная карточка заказа",
            description = "Возвращает финансовый чек со всеми позициями, статусами возвратов и причиной отказа оплаты"
    )
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER', 'CASHIER')")
    @GetMapping("/{orderId}")
    @ResponseStatus(HttpStatus.OK)
    public OrderDetailsResponse getOrderById(@PathVariable Long orderId) {
        return orderService.getOrderById(orderId);
    }

    @Operation(
            summary = "Запрос на полный возврат заказа",
            description = "Переводит все оставшиеся активные билеты чека в REFUND_PENDING и асинхронно запускает возврат"
    )
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER', 'CASHIER')")
    @PostMapping("/{orderId}/refund")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public OrderDetailsResponse refundFullOrder(@PathVariable Long orderId) {
        return orderService.refundFullOrder(orderId);
    }

    @Operation(
            summary = "Запрос на частичный возврат одной позиции заказа",
            description = "Переводит выбранную позицию в REFUND_PENDING и асинхронно запускает возврат по orderId и itemId"
    )
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER', 'CASHIER')")
    @PostMapping("/{orderId}/items/{itemId}/refund")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public OrderDetailsResponse refundOrderItem(
            @PathVariable Long orderId,
            @PathVariable Long itemId
    ) {
        return orderService.refundOrderItem(orderId, itemId);
    }
}
