package com.growfin.datasync.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/** Checks the admin's username and password. */
@Service
public class AuthService {

    private final String adminUsername;
    private final String adminPasswordHash;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public AuthService(
            @Value("${security.admin-username}") String adminUsername,
            @Value("${security.admin-password-hash}") String adminPasswordHash,
            PasswordEncoder passwordEncoder,
            JwtService jwtService) {
        this.adminUsername = adminUsername;
        this.adminPasswordHash = adminPasswordHash;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    /** Gives a token, or throws BadCredentialsException. */
    public String login(String username, String password) {
        boolean usernameIsRight = adminUsername.equals(username);
        boolean passwordIsRight = passwordEncoder.matches(password, adminPasswordHash);
        if (!usernameIsRight || !passwordIsRight) {
            // The same message for both, so nobody learns which one was right
            throw new BadCredentialsException("Wrong username or password");
        }
        return jwtService.createToken(username);
    }
}
