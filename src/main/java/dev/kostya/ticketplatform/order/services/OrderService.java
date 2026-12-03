package dev.kostya.ticketplatform.order.services;

import dev.kostya.ticketplatform.common.dto.base.PageModel;
import dev.kostya.ticketplatform.common.enums.Role;
import dev.kostya.ticketplatform.order.dto.request.CashierCheckoutRequest;
import dev.kostya.ticketplatform.order.dto.request.CheckoutRequest;
import dev.kostya.ticketplatform.order.dto.request.OrderFilter;
import dev.kostya.ticketplatform.order.dto.response.*;
import dev.kostya.ticketplatform.order.enums.ClientTicketFilter;
import org.springframework.data.domain.Pageable;

public interface OrderService {

    // --- Клиентские операции ---
    CheckoutAcceptedResponse checkout(Long sessionId, Long userId, Role role, CheckoutRequest request);

    CheckoutStatusResponse getCheckoutStatus(Long orderOwnerId, String orderNumber);

    PageModel<TicketResponse> getMyTickets(Long userId, ClientTicketFilter filter, Pageable pageable);

    TicketResponse getMyTicketById(Long userId, Long itemId);

    TicketResponse refundMyTicket(Long userId, Long itemId);

    // --- Операции кассира / менеджера / админа ---
    OrderDetailsResponse cashierCheckout(Long sessionId, Long cashierId, Role role, CashierCheckoutRequest request);

    OrderDetailsResponse refundOrderItem(Long orderId, Long itemId);

    OrderDetailsResponse refundFullOrder(Long orderId);

    PageModel<OrderSummaryResponse> searchOrders(OrderFilter filter, Pageable pageable);

    OrderDetailsResponse getOrderById(Long orderId);

}
