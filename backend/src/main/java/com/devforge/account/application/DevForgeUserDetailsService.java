package com.devforge.account.application;

import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.devforge.account.domain.User;
import com.devforge.account.infra.UserRepository;
import com.devforge.common.security.AuthenticatedUser;

@Service
public class DevForgeUserDetailsService implements UserDetailsService {

    private final UserRepository users;

    public DevForgeUserDetailsService(UserRepository users) {
        this.users = users;
    }

    @Override
    @Transactional(readOnly = true)
    public UserDetails loadUserByUsername(String email) {
        return users.findByEmail(User.normalizeEmail(email))
                .map(DevForgeUserDetailsService::toPrincipal)
                .orElseThrow(() -> new UsernameNotFoundException("Unknown user"));
    }

    static AuthenticatedUser toPrincipal(User user) {
        return new AuthenticatedUser(user.getId(), user.getEmail(), user.getRole().name(), user.isEnabled(),
                user.getPasswordHash());
    }
}
