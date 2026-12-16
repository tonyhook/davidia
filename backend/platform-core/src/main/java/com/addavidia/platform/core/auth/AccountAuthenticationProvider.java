package com.addavidia.platform.core.auth;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;

final class AccountAuthenticationProvider extends DaoAuthenticationProvider {
    AccountAuthenticationProvider(
            EntryAccess access,
            HttpServletRequest request,
            PasswordEncoder encoder) {
        super(username -> access.login(request.getServerName(), username)
                .orElseThrow(() -> new UsernameNotFoundException("Unknown user")));
        setPasswordEncoder(encoder);
    }

    @Override
    protected Authentication createSuccessAuthentication(
            Object principal,
            Authentication authentication,
            UserDetails user) {
        // Keep the password hash out of the session.
        var account = ((Credentials) user).principal();
        return super.createSuccessAuthentication(account, authentication, user);
    }
}
