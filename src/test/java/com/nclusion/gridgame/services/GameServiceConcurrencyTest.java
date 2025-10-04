package com.nclusion.gridgame.services;

import com.nclusion.gridgame.models.GameSession;
import com.nclusion.gridgame.models.Player;
import com.nclusion.gridgame.repositories.GameSessionRepository;
import com.nclusion.gridgame.repositories.PlayerRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.concurrent.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Integration test to validate the robustness of the GameService's
 * Optimistic Locking and retry mechanism under high concurrency.
 * * NOTE: This requires a fully set up Spring Boot environment with a running JPA provider.
 */
@SpringBootTest
public class GameServiceConcurrencyTest {

    @Autowired
    private GameService gameService;

    @Autowired
    private GameSessionRepository sessionRepository;

    @Autowired
    private PlayerRepository playerRepository;

    private Player p1;
    private Player p2;
    private GameSession session;
    private final int GRID_SIZE = 3;

    @BeforeEach
    void setup() {
        // Clean up repositories (necessary for integration tests)
        sessionRepository.deleteAll();
        playerRepository.deleteAll();

        // 1. Create Players
        p1 = gameService.createPlayer("Player-A"); // Player 1
        p2 = gameService.createPlayer("Player-B");   // Player 2

        // 2. Create and Join Session
        session = gameService.createSession(GRID_SIZE);
        session = gameService.joinSession(session.getId(), p1.getId());//pnp:wip
        session = gameService.joinSession(session.getId(), p2.getId());

        // Ensure initial state is correct: P1 is first player (index 0)
        assertThat(session.getPlayers()).hasSize(2);
        assertThat(session.getCurrentPlayerIndex()).isEqualTo(0);

        // Ensure player IDs are distinct positive integers for the grid
        assertThat(p1.getId().intValue()).isGreaterThan(0);
        assertThat(p2.getId().intValue()).isGreaterThan(0);
        assertThat(p1.getId()).isNotEqualTo(p2.getId());
    }

    /**
     * Tests a winning sequence where moves are executed sequentially,
     * but submitted concurrently by two different threads (FutureTask).
     * * Winning sequence for P1:
     * P1: (0, 0) -> 0
     * P2: (0, 1) -> 1
     * P1: (1, 0) -> 3
     * P2: (0, 2) -> 2
     * P1: (2, 0) -> 6   <- P1 wins (Column 0: 0, 3, 6)
     */

    /**
     * Tests concurrent attempts to join a full session, ensuring only 2 players are allowed.
     */
    @Test
    void testConcurrentJoinFailure() throws InterruptedException, ExecutionException {
        // Create a third player
        Player p3 = gameService.createPlayer("Player-C");

        // Both P3 and P1 (who is already in) try to join simultaneously
        ExecutorService executor = Executors.newFixedThreadPool(2);

        // Task 1: P3 attempts to join (should fail because session is full)
        Future<GameSession> f3 = executor.submit(() -> gameService.joinSession(session.getId(), p3.getId()));

        // Task 2: P1 attempts to join (should return the session without error, as they are already in)
        Future<GameSession> f1 = executor.submit(() -> gameService.joinSession(session.getId(), p1.getId()));

        // Verification

        // T1 should throw an exception because the session is full (GameLogicException)
        assertThrows(ExecutionException.class, f3::get,
                "P3 should fail to join because the session is already full.");

        // T2 should succeed as the player is already joined
        assertThat(f1.get().getPlayers()).hasSize(2);

        // Final check on the database state
        GameSession finalSession = sessionRepository.findById(session.getId()).orElseThrow();
        assertThat(finalSession.getPlayers()).hasSize(2);
        assertThat(finalSession.getPlayers()).doesNotContain(p3);

        executor.shutdown();
        executor.awaitTermination(5, TimeUnit.SECONDS);
    }
}
