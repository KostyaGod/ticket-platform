package dev.kostya.ticketplatform.auth.events;

import dev.kostya.ticketplatform.auth.enums.UserStatus;
import dev.kostya.ticketplatform.auth.services.SessionService;
import dev.kostya.ticketplatform.auth.services.StaffAccessService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
@RequiredArgsConstructor
public class AuthEventListener {
    private final SessionService sessionService;
    private final StaffAccessService staffAccessService;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onAuthAccessEvent(AuthAccessEvent event) {
        staffAccessService.invalidate( event.userId() );
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onOrganizationUsersAccessChanged(OrganizationUsersAccessChangedEvent event) {
        staffAccessService.invalidateAll( event.userIds() );
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onUserAccessAttributesChanged(UserDomainEvent.AccessAttributesChanged event) {
        if (event.newStatus() == UserStatus.BLOCKED || event.roleChanged()) {
            sessionService.deleteAllSessions( event.userId() );
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onPasswordChanged(UserDomainEvent.PasswordChanged event) {
        sessionService.deleteAllSessions( event.userId() );
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onUserDeleted(UserDomainEvent.Deleted event) {
        sessionService.deleteAllSessions( event.userId() );
    }
}
