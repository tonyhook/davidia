package com.addavidia.platform.core.auth;

import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

@Service
class UserService implements UserDetailsService {
    private final UserRepository users;

    UserService(UserRepository users) {
        this.users = users;
    }

    @Override
    public UserDetails loadUserByUsername(String username) {
        var credentials = users.findAdminCredentials(username)
                .orElseThrow(() -> new UsernameNotFoundException("Unknown administrator"));
        return User.withUsername(credentials.username()).password(credentials.passwordHash())
                .roles("GLOBAL_ADMIN").build();
    }

    CurrentUserProfile currentUser(String username) {
        return users.getProfile(username);
    }
}
