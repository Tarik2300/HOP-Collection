package dk.hop.collection.repository;

import dk.hop.collection.model.AppUser;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
class AppUserRepositoryTest {

    @Autowired
    private AppUserRepository userRepository;

    @Autowired
    private EntityManager entityManager;

    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();

    @Test
    void savesUserWithPasswordHashAndFindsByUsername() {
        String password = "test-password-123";
        String hash = encoder.encode(password);
        AppUser saved = userRepository.saveAndFlush(new AppUser("testuser", hash));
        Long id = saved.getId();

        entityManager.clear();

        AppUser found = userRepository.findByUsername("testuser").orElseThrow();
        assertNotNull(id);
        assertEquals(id, found.getId());
        assertEquals(hash, found.getPasswordHash());
        assertNotEquals(password, found.getPasswordHash());
        assertTrue(encoder.matches(password, found.getPasswordHash()));
        assertTrue(userRepository.existsByUsername("testuser"));
    }

    @Test
    void returnsEmptyForUnknownUsername() {
        assertTrue(userRepository.findByUsername("unknown").isEmpty());
        assertFalse(userRepository.existsByUsername("unknown"));
    }

    @Test
    void rejectsDuplicateUsernameInDatabase() {
        String hash = encoder.encode("test-password-123");
        userRepository.saveAndFlush(new AppUser("testuser", hash));

        assertThrows(DataIntegrityViolationException.class,
                () -> userRepository.saveAndFlush(new AppUser("testuser", hash)));
    }
}
