package dev.kostya.ticketplatform.order.websocket;

import dev.kostya.ticketplatform.common.enums.Role;
import dev.kostya.ticketplatform.common.enums.ScopedRole;
import dev.kostya.ticketplatform.common.security.AccessScope;
import dev.kostya.ticketplatform.common.security.UserPrincipal;
import dev.kostya.ticketplatform.order.entity.OrderSessionSnapshot;
import dev.kostya.ticketplatform.order.repositories.SessionSnapshotRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class StompAuthChannelInterceptorTest {

    @Mock
    private WsQueueTokenVerifier queueTokenVerifier;
    @Mock
    private SessionSnapshotRepository sessionSnapshotRepository;
    @Mock
    private MessageChannel channel;

    @InjectMocks
    private StompAuthChannelInterceptor interceptor;

    @Test
    void preSend_connectWithoutUser_throwsAccessDeniedException() {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.CONNECT);
        Message<byte[]> message = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());

        assertThrows(AccessDeniedException.class, () -> interceptor.preSend(message, channel));
    }

    @Test
    void preSend_connectWithAuthenticatedPrincipal_passesThrough() {
        UserPrincipal principal = new UserPrincipal(5L, Role.ROLE_CLIENT);
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.CONNECT);
        accessor.setUser(authOf(principal));
        Message<byte[]> message = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());

        assertSame(message, interceptor.preSend(message, channel));
    }

    @Test
    void preSend_subscribeToUnsupportedDestination_throwsAccessDeniedException() {
        UserPrincipal principal = new UserPrincipal(5L, Role.ROLE_CLIENT);
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        accessor.setUser(authOf(principal));
        accessor.setDestination("/topic/admin/events");
        Message<byte[]> message = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());

        assertThrows(AccessDeniedException.class, () -> interceptor.preSend(message, channel));
    }

    @Test
    void preSend_subscribeWhenWaitingRoomDisabled_allowsWithoutQueueToken() {
        UserPrincipal principal = new UserPrincipal(5L, Role.ROLE_CLIENT);
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        accessor.setUser(authOf(principal));
        accessor.setDestination("/topic/sessions/10/seats");
        Message<byte[]> message = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());

        when(queueTokenVerifier.isWaitingRoomEnabled()).thenReturn(false);

        assertSame(message, interceptor.preSend(message, channel));
        verify(queueTokenVerifier, never()).isValidToken(any(), any(), any());
    }

    @Test
    void preSend_subscribeAdminWhenWaitingRoomEnabled_bypassesQueueToken() {
        UserPrincipal admin = new UserPrincipal(1L, Role.ROLE_ADMIN);
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        accessor.setUser(authOf(admin));
        accessor.setDestination("/topic/sessions/10/seats");
        Message<byte[]> message = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());

        when(queueTokenVerifier.isWaitingRoomEnabled()).thenReturn(true);

        assertSame(message, interceptor.preSend(message, channel));
        verifyNoInteractions(sessionSnapshotRepository);
        verify(queueTokenVerifier, never()).isValidToken(any(), any(), any());
    }

    @Test
    void preSend_subscribeVenueStaffWithTicketRead_bypassesQueueToken() {
        UserPrincipal staff = new UserPrincipal(
                7L, Role.ROLE_STAFF, List.of(new AccessScope(100L, 200L, ScopedRole.CASHIER))
        );
        OrderSessionSnapshot snapshot = new OrderSessionSnapshot();
        snapshot.setId(10L);
        snapshot.setOrganizationId(100L);
        snapshot.setVenueId(200L);

        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        accessor.setUser(authOf(staff));
        accessor.setDestination("/topic/sessions/10/seats");
        Message<byte[]> message = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());

        when(queueTokenVerifier.isWaitingRoomEnabled()).thenReturn(true);
        when(sessionSnapshotRepository.findById(10L)).thenReturn(Optional.of(snapshot));

        assertSame(message, interceptor.preSend(message, channel));
        verify(queueTokenVerifier, never()).isValidToken(any(), any(), any());
    }

    @Test
    void preSend_subscribeClientWithInvalidQueueToken_throwsAccessDeniedException() {
        UserPrincipal client = new UserPrincipal(5L, Role.ROLE_CLIENT);
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        accessor.setUser(authOf(client));
        accessor.setDestination("/topic/sessions/10/seats");
        accessor.addNativeHeader("X-Queue-Token", "bad-token");
        Message<byte[]> message = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());

        when(queueTokenVerifier.isWaitingRoomEnabled()).thenReturn(true);
        when(sessionSnapshotRepository.findById(10L)).thenReturn(Optional.empty());
        when(queueTokenVerifier.isValidToken("bad-token", 5L, 10L)).thenReturn(false);

        assertThrows(AccessDeniedException.class, () -> interceptor.preSend(message, channel));
    }

    @Test
    void preSend_subscribeClientWithValidQueueToken_passesThrough() {
        UserPrincipal client = new UserPrincipal(5L, Role.ROLE_CLIENT);
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        accessor.setUser(authOf(client));
        accessor.setDestination("/topic/sessions/10/seats");
        accessor.addNativeHeader("X-Queue-Token", "valid-token");
        Message<byte[]> message = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());

        when(queueTokenVerifier.isWaitingRoomEnabled()).thenReturn(true);
        when(sessionSnapshotRepository.findById(10L)).thenReturn(Optional.empty());
        when(queueTokenVerifier.isValidToken("valid-token", 5L, 10L)).thenReturn(true);

        assertSame(message, interceptor.preSend(message, channel));
    }

    private UsernamePasswordAuthenticationToken authOf(UserPrincipal principal) {
        return new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities());
    }
}
