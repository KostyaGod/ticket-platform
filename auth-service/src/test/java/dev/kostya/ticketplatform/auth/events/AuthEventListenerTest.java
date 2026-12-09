package dev.kostya.ticketplatform.auth.events;

import dev.kostya.ticketplatform.auth.enums.UserStatus;
import dev.kostya.ticketplatform.auth.services.SessionService;
import dev.kostya.ticketplatform.auth.services.StaffAccessService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthEventListenerTest {

    @Mock
    private SessionService sessionService;
    @Mock
    private StaffAccessService staffAccessService;

    @InjectMocks
    private AuthEventListener listener;

    @Test
    void onAuthAccessEvent_invalidatesStaffAccessCache() {
        listener.onAuthAccessEvent(new ScopeDomainEvent.Assigned(42L));

        verify(staffAccessService).invalidate(42L);
        verifyNoInteractions(sessionService);
    }

    @Test
    void onOrganizationUsersAccessChanged_invalidatesAllAffectedUsers() {
        listener.onOrganizationUsersAccessChanged(new OrganizationUsersAccessChangedEvent(List.of(1L, 2L)));

        verify(staffAccessService).invalidateAll(List.of(1L, 2L));
        verifyNoInteractions(sessionService);
    }

    @Test
    void onUserAccessAttributesChanged_whenBlocked_deletesAllSessions() {
        listener.onUserAccessAttributesChanged(new UserDomainEvent.AccessAttributesChanged(10L, UserStatus.BLOCKED, false));

        verify(sessionService).deleteAllSessions(10L);
    }

    @Test
    void onUserAccessAttributesChanged_whenRoleChanged_deletesAllSessions() {
        listener.onUserAccessAttributesChanged(new UserDomainEvent.AccessAttributesChanged(10L, UserStatus.ACTIVE, true));

        verify(sessionService).deleteAllSessions(10L);
    }

    @Test
    void onUserAccessAttributesChanged_whenActiveAndRoleUnchanged_doesNotDeleteSessions() {
        listener.onUserAccessAttributesChanged(new UserDomainEvent.AccessAttributesChanged(10L, UserStatus.ACTIVE, false));

        verifyNoInteractions(sessionService);
    }

    @Test
    void onPasswordChanged_deletesAllSessions() {
        listener.onPasswordChanged(new UserDomainEvent.PasswordChanged(10L));

        verify(sessionService).deleteAllSessions(10L);
    }

    @Test
    void onUserDeleted_deletesAllSessions() {
        listener.onUserDeleted(new UserDomainEvent.Deleted(10L));

        verify(sessionService).deleteAllSessions(10L);
    }
}
