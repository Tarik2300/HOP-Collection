package dk.hop.collection.service;

import dk.hop.collection.model.AppUser;
import dk.hop.collection.repository.AppUserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

@Service
public class RegistrationService {

    private final AppUserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public RegistrationService(AppUserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    public void register(String username, String password) {
        String normalized = normalizeUsername(username);
        if (normalized.isBlank() || normalized.length() > 100
                || normalized.codePoints().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("Enter a valid username (up to 100 characters).");
        }

        if (password == null || password.isBlank()
                || password.codePointCount(0, password.length()) < 12
                || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new IllegalArgumentException("Password must contain at least 12 characters and at most 72 UTF-8 bytes.");
        }

        if (userRepository.existsByUsername(normalized)) {
            throw new IllegalArgumentException("That username is already taken.");
        }

        // Hash before creating the entity. Never store the raw password.
        String hash = passwordEncoder.encode(password);
        userRepository.saveAndFlush(new AppUser(normalized, hash));
    }

    public static String normalizeUsername(String username) {
        return username == null ? "" : username.strip().toLowerCase(Locale.ROOT);
    }
}
