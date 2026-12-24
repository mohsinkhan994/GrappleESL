package com.grapple.esl.auth;

import java.util.Locale;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
public class AccountFactory {
    private final PasswordEncoder passwords;

    public AccountFactory(PasswordEncoder passwords) {
        this.passwords = passwords;
    }

    public UserAccount create(
            String name,
            String email,
            String password,
            String role,
            String companyId,
            String storeId) {
        String displayName = name.strip();
        String initials =
                java.util.Arrays.stream(displayName.split("\\s+"))
                        .limit(2)
                        .map(part -> part.substring(0, part.offsetByCodePoints(0, 1)))
                        .collect(Collectors.joining())
                        .toUpperCase(Locale.ROOT);
        return new UserAccount(
                UUID.randomUUID().toString(),
                email.strip().toLowerCase(Locale.ROOT),
                displayName,
                initials,
                role,
                companyId,
                storeId,
                passwords.encode(password),
                false,
                0,
                0);
    }
}
