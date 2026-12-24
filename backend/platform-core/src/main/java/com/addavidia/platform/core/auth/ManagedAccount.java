package com.addavidia.platform.core.auth;

import java.util.List;

import com.addavidia.platform.core.error.InvalidInputException;
import com.addavidia.platform.core.error.ResourceConflictException;
import com.addavidia.platform.core.error.ResourceNotFoundException;
import org.springframework.security.access.AccessDeniedException;

record ManagedAccount(long id, String username, boolean enabled, Long memberId,
        boolean memberEnabled, boolean administrator, boolean external) {
    record Create(String username, String password) {
        @Override
        public String toString() {
            return "Create[redacted]";
        }
    }

    record Password(String password) {
        @Override
        public String toString() {
            return "Password[redacted]";
        }
    }

    enum Attribute {
        ENABLED,
        MEMBERSHIP,
        ADMINISTRATOR
    }

    record Change(Attribute attribute, Boolean value) {
    }

    static ManagedAccount find(List<ManagedAccount> accounts, long id) {
        return accounts.stream()
                .filter(account -> account.id() == id)
                .findFirst()
                .orElseThrow(ResourceNotFoundException::new);
    }

    void checkPasswordReset(long actorId) {
        if (external || id == actorId) {
            throw new AccessDeniedException("Cannot reset this account");
        }
    }

    void checkChange(Change change, List<ManagedAccount> accounts) {
        if (change.attribute() == null || change.value() == null
                || (change.attribute() == Attribute.MEMBERSHIP && memberId == null)) {
            throw new InvalidInputException();
        }
        if (change.attribute() == Attribute.ENABLED && external) {
            throw new AccessDeniedException("Cannot change an external account");
        }
        if (change.attribute() == Attribute.ADMINISTRATOR && change.value() && !administrator
                && (!enabled || !memberEnabled)) {
            throw new InvalidInputException();
        }
        if (!change.value() && activeAdministrator() && accounts.stream()
                .noneMatch(other -> other.id() != id && other.activeAdministrator())) {
            throw new ResourceConflictException();
        }
    }

    boolean activeAdministrator() {
        return enabled && memberEnabled && administrator;
    }
}
