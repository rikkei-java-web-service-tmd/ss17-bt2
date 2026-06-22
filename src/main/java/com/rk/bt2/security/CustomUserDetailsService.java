package com.rk.bt2.security;

import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

@Service
public class CustomUserDetailsService implements UserDetailsService {

    private final PasswordEncoder passwordEncoder;

    public CustomUserDetailsService(PasswordEncoder passwordEncoder) {
        this.passwordEncoder = passwordEncoder;
    }

    private final Map<String, String[]> inMemoryUsers = Map.of(
            "admin", new String[]{"ROLE_ADMIN", "ROLE_STAFF"},
            "staff", new String[]{"ROLE_STAFF"}
    );

    private final Map<String, String> inMemoryPasswords = Map.of(
            "admin", "admin123",
            "staff", "staff123"
    );

    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        if (!inMemoryUsers.containsKey(username)) {
            throw new UsernameNotFoundException("User not found: " + username);
        }
        String[] roles = inMemoryUsers.get(username);
        String rawPassword = inMemoryPasswords.get(username);
        List<SimpleGrantedAuthority> authorities = List.of(roles).stream()
                .map(SimpleGrantedAuthority::new)
                .toList();
        return new User(username, passwordEncoder.encode(rawPassword), authorities);
    }
}
