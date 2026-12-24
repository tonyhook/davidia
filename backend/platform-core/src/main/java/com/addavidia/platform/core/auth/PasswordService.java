package com.addavidia.platform.core.auth;

import com.addavidia.platform.core.error.InvalidInputException;
import com.addavidia.platform.core.error.ResourceConflictException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
class PasswordService {
    private final UserRepository users;
    private final PasswordEncoder encoder;

    PasswordService(UserRepository users, PasswordEncoder encoder) {
        this.users = users;
        this.encoder = encoder;
    }

    void change(AccountPrincipal principal, String current, String password) {
        var hash = users.currentHash(principal).orElseThrow(InvalidInputException::new);
        if (current == null || !encoder.matches(current, hash)) {
            throw new InvalidInputException();
        }
        reset(principal.userId(), principal.sessionVersion(), password);
    }

    void reset(long userId, long sessionVersion, String password) {
        if (!users.replacePassword(userId,
                sessionVersion,
                AccountProvisioner.validateAndHash(password, encoder))) {
            throw new ResourceConflictException();
        }
    }
}
