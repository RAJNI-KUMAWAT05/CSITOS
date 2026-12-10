package com.csitos.auth.service;

import com.csitos.user.entity.Role;
import com.csitos.user.entity.User;
import com.csitos.user.repository.UserRepository;
import java.util.Locale;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Creates the first administrator when invoked with --bootstrap-admin or CSITOS_BOOTSTRAP_ADMIN_ENABLED=true. */
@Component
public class AdminBootstrapRunner implements ApplicationRunner {
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public AdminBootstrapRunner(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        boolean cliRequested = args != null && args.containsOption("bootstrap-admin");
        boolean envRequested = "true".equalsIgnoreCase(readEnv("CSITOS_BOOTSTRAP_ADMIN_ENABLED"));
        if (!cliRequested && !envRequested) {
            return;
        }
        if (userRepository.existsByRole(Role.ADMIN)) {
            return;
        }

        String fullName = requiredEnvironment("CSITOS_BOOTSTRAP_ADMIN_NAME");
        String email = requiredEnvironment("CSITOS_BOOTSTRAP_ADMIN_EMAIL").trim().toLowerCase(Locale.ROOT);
        String password = requiredEnvironment("CSITOS_BOOTSTRAP_ADMIN_PASSWORD");
        if (userRepository.existsByEmailIgnoreCase(email)) {
            return;
        }

        userRepository.saveAndFlush(new User(fullName.trim(), email,
                passwordEncoder.encode(password), Role.ADMIN));
    }

    protected String readEnv(String name) {
        String value = System.getenv(name);
        return value == null ? "" : value.trim();
    }

    private String requiredEnvironment(String name) {
        String value = readEnv(name);
        if (value.isBlank()) {
            throw new IllegalStateException("Administrator bootstrap requires " + name);
        }
        return value;
    }
}
