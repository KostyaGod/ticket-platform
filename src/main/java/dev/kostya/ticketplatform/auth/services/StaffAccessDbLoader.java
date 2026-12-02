package dev.kostya.ticketplatform.auth.services;

import dev.kostya.ticketplatform.auth.entity.User;
import dev.kostya.ticketplatform.auth.enums.UserStatus;
import dev.kostya.ticketplatform.auth.repositories.ScopeRepository;
import dev.kostya.ticketplatform.auth.repositories.UserRepository;
import dev.kostya.ticketplatform.common.enums.Role;
import dev.kostya.ticketplatform.common.security.AccessScope;
import dev.kostya.ticketplatform.common.security.StaffAccessSnapshot;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Component
@RequiredArgsConstructor
public class StaffAccessDbLoader {
    private final UserRepository userRepository;
    private final ScopeRepository scopeRepository;

    @Transactional(readOnly = true)
    public StaffAccessSnapshot loadFromDb(Long userId) {
        User user = userRepository.findById( userId )
                .orElse(null);
        if (user == null || user.isDeleted() || user.getUserStatus() != UserStatus.ACTIVE) {
            return StaffAccessSnapshot.inactive(
                    userId,
                    user != null ? user.getRole() : Role.ROLE_CLIENT
            );
        }

        List<AccessScope> scopes = user.getRole() == Role.ROLE_STAFF
                ? scopeRepository.findActiveAccessScopesByUserId( userId )
                : List.of();

        return new StaffAccessSnapshot(
                userId, user.getRole(), true, scopes
        );
    }
}
