package dev.kostya.ticketplatform.waitingroom.services;

import dev.kostya.ticketplatform.waitingroom.config.WaitingRoomProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

class JjwtQueueTokenServiceTest {

    private JjwtQueueTokenService tokenService;

    @BeforeEach
    void setUp() {
        WaitingRoomProperties properties = new WaitingRoomProperties();
        properties.setTokenSecret("waiting-room-unit-test-secret-key-at-least-32-bytes");
        tokenService = new JjwtQueueTokenService(properties);
    }

    @Test
    void generateAndValidate_validToken_returnsTrue() {
        String token = tokenService.generateToken(42L, 10L, Instant.now().plusSeconds(300));

        assertNotNull(token);
        assertTrue(tokenService.isValidToken(token, 42L, 10L));
    }

    @Test
    void isValidToken_wrongUserOrSession_returnsFalse() {
        String token = tokenService.generateToken(42L, 10L, Instant.now().plusSeconds(300));

        assertFalse(tokenService.isValidToken(token, 99L, 10L));
        assertFalse(tokenService.isValidToken(token, 42L, 99L));
    }

    @Test
    void isValidToken_expiredToken_returnsFalse() {
        String token = tokenService.generateToken(42L, 10L, Instant.now().minusSeconds(60));

        assertFalse(tokenService.isValidToken(token, 42L, 10L));
    }

    @Test
    void isValidToken_blankNullOrTampered_returnsFalse() {
        assertFalse(tokenService.isValidToken(null, 42L, 10L));
        assertFalse(tokenService.isValidToken("   ", 42L, 10L));
        assertFalse(tokenService.isValidToken("not-a-jwt", 42L, 10L));
        assertFalse(tokenService.isValidToken("some.token.here", null, 10L));
        assertFalse(tokenService.isValidToken("some.token.here", 42L, null));
    }
}
