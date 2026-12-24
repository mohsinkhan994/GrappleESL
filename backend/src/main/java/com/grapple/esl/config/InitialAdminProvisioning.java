package com.grapple.esl.config;

import com.grapple.esl.auth.AccountFactory;
import com.grapple.esl.auth.UserRepository;
import jakarta.validation.Validator;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@Profile("prod & provision-admin")
public class InitialAdminProvisioning implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(InitialAdminProvisioning.class);

    private record Credentials(
            @NotBlank @Size(max = 200) String name,
            @NotBlank @Email @Size(max = 254) String email,
            @NotBlank @Size(min = 12, max = 128) String password) {}

    private final UserRepository users;
    private final AccountFactory accounts;
    private final Validator validator;
    private final String name;
    private final String email;
    private final String passwordFile;

    public InitialAdminProvisioning(
            UserRepository users,
            AccountFactory accounts,
            Validator validator,
            @Value("${GRAPPLE_ESL_INITIAL_ADMIN_NAME:}") String name,
            @Value("${GRAPPLE_ESL_INITIAL_ADMIN_EMAIL:}") String email,
            @Value("${GRAPPLE_ESL_INITIAL_ADMIN_PASSWORD_FILE:}") String passwordFile) {
        this.users = users;
        this.accounts = accounts;
        this.validator = validator;
        this.name = name;
        this.email = email;
        this.passwordFile = passwordFile;
    }

    @Override
    @Transactional(rollbackFor = IOException.class)
    public void run(ApplicationArguments args) throws IOException {
        users.lockForInitialAdmin();
        if (users.hasSuperAdmin()) {
            log.info("The initial Super Admin already exists.");
            return;
        }

        Credentials credentials =
                new Credentials(
                        name.strip(), email.strip().toLowerCase(Locale.ROOT), readPassword());
        if (!validator.validate(credentials).isEmpty()) {
            throw new IllegalStateException(
                    "Set a valid initial Super Admin name and email and a 12–128 character password.");
        }
        if (users.findByEmail(credentials.email()).isPresent()) {
            throw new IllegalStateException("The initial Super Admin email is already in use.");
        }

        users.insert(
                accounts.create(
                        credentials.name(),
                        credentials.email(),
                        credentials.password(),
                        "admin",
                        null,
                        null));
        log.info("Initial Super Admin created.");
    }

    private String readPassword() throws IOException {
        if (passwordFile.isBlank()) {
            throw new IllegalStateException("Set GRAPPLE_ESL_INITIAL_ADMIN_PASSWORD_FILE.");
        }
        return Files.readString(Path.of(passwordFile)).replaceFirst("\\r?\\n\\z", "");
    }
}
