package com.nclusion.gridgame.services;

import com.nclusion.gridgame.models.GameSession;
import com.nclusion.gridgame.repositories.GameSessionRepository;
import com.nclusion.gridgame.models.Player;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;

/**
 * A Spring Boot CommandLineRunner component that executes automatically on startup.
 * It simulates high concurrency by running multiple games simultaneously
 * across several threads to stress-test the GameService's Optimistic Locking
 * and retry mechanism.
 */
@Component
public class GameSimulationScript implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(GameSimulationScript.class);
    private static final int NUM_GAMES_TO_SIMULATE = 20;
    private static final int GRID_SIZE = 3;
    private static final int THREAD_POOL_SIZE = 5; // Limit concurrency to avoid overwhelming the database

    // Sequence of moves that ensures P1 wins on move 5 (cells 0, 3, 6 form a column win)
    private static final int[] TARGETED_CELL_SEQUENCE = new int[] { 0, 1, 3, 2, 6 };

    private final GameService gameService;
    private final GameSessionRepository sessionRepository;

    @Autowired
    public GameSimulationScript(GameService gameService, GameSessionRepository sessionRepository) {
        this.gameService = gameService;
        this.sessionRepository = sessionRepository;
    }

    @Override
    public void run(String... args) throws Exception {
        log.info("--- Starting High Concurrency Game Simulation ({} games) ---", NUM_GAMES_TO_SIMULATE);

        // 1. Create a fixed thread pool to manage concurrent execution
        ExecutorService executor = Executors.newFixedThreadPool(THREAD_POOL_SIZE);

        // 2. Create the players and sessions before starting the simulation
        Long[] sessionIds = new Long[NUM_GAMES_TO_SIMULATE];
        Player playerX = gameService.createPlayer("Concurrent_X");//TODO pnp..are we creating new players for each run? ?? only 2 players playing all 20-games or can i have multiple players playing concurrently?
        Player playerO = gameService.createPlayer("Concurrent_O");

        // Initialize all game sessions
        IntStream.range(0, NUM_GAMES_TO_SIMULATE).forEach(i -> {
            GameSession session = gameService.createSession(GRID_SIZE);
            sessionIds[i] = session.getId();
        });

        // 3. Submit simulation tasks to the executor
        IntStream.range(0, NUM_GAMES_TO_SIMULATE).forEach(gameNumber -> {
            Long sessionId = sessionIds[gameNumber];
            executor.submit(() -> {
                try {
                    // Game 0 runs the targeted, high-contention sequence.
                    if (gameNumber == 0) {
                        runTargetedWinningSimulation(gameNumber, sessionId, playerX.getId(), playerO.getId());
                    } else {
                        // Games 1-19 run the general, random sequence.
                        runRandomSimulation(gameNumber, sessionId, playerX.getId(), playerO.getId());
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    log.error("Game simulation interrupted for session {}", sessionId, e);
                } catch (RuntimeException e) {
                    log.error("Game simulation failed for session {}: {}", sessionId, e.getMessage());
                }
            });
        });

        // 4. Shut down and wait for all tasks to complete
        executor.shutdown();
        if (executor.awaitTermination(30, TimeUnit.SECONDS)) {
            log.info("--- All concurrent simulations finished successfully. ---");
        } else {
            log.error("--- Timeout reached. Not all concurrent simulations completed. ---");
        }

        // 5. Verification
        verifySimulationResults(sessionIds);
    }

    /**
     * This Runs a simulation using the exact winning sequence to maximize concurrency conflicts.
     */
    private void runTargetedWinningSimulation(int gameNumber, Long sessionId, Long playerXId, Long playerOId) throws InterruptedException {
        // Players join the session. This is the first write operation.
        gameService.joinSession(sessionId, playerXId);
        gameService.joinSession(sessionId, playerOId);

        Long currentPlayerId = playerXId;
        GameSession session = gameService.getSession(sessionId).get();

        // The sequence ensures P1 (playerXId) wins
        for (int i = 0; i < TARGETED_CELL_SEQUENCE.length && !session.isFinished(); i++) {
            int cellIndex = TARGETED_CELL_SEQUENCE[i];

            try {
                // just introduce a pause to increase the chance of concurrent transaction conflict
                Thread.sleep(10);

                // Make the move (this is the transactional operation that may fail and retry)
                session = gameService.makeMove(sessionId, currentPlayerId, cellIndex);

                log.debug("Game {} (Targeted): Player {} moved to cell {} (Ver: {})",
                        gameNumber, currentPlayerId, cellIndex, session.getVersion());

                // Switching player for next iteration
                currentPlayerId = session.getPlayers().get(session.getCurrentPlayerIndex()).getId();

            } catch (GameService.GameLogicException e) {
                log.warn("Targeted Game {} logic exception: {}", gameNumber, e.getMessage());
                break;
            }
        }

        logSimulationOutcome(gameNumber, sessionId, session);
    }


    /**
     * Runs a general simulation where players simply take the next available cell.
     */
    private void runRandomSimulation(int gameNumber, Long sessionId, Long playerXId, Long playerOId) throws InterruptedException {
        // Players join the session.
        gameService.joinSession(sessionId, playerXId);
        gameService.joinSession(sessionId, playerOId);

        Long currentPlayerId = playerXId;
        int moveCount = 0;
        GameSession session = gameService.getSession(sessionId).get();

        // Continue playing until the game is finished
        while (!session.isFinished()) {
            if (moveCount >= session.getGridSize() * session.getGridSize()) break; // Safety break

            // Find the next available cell index (simple strategy: first empty cell)
            int cellIndex = findNextEmptyCell(session.getGrid());
            if (cellIndex == -1) break;

            try {
                // Just introduce a pause to increase the chance of concurrent transaction conflict
                Thread.sleep(10);

                // Make the move (this is the transactional operation that may fail and retry)
                session = gameService.makeMove(sessionId, currentPlayerId, cellIndex);

                log.debug("Game {} (Random): Player {} moved to cell {} (Ver: {})",
                        gameNumber, currentPlayerId, cellIndex, session.getVersion());

                // Switching player for next iteration
                currentPlayerId = session.getPlayers().get(session.getCurrentPlayerIndex()).getId();
                moveCount++;

            } catch (GameService.GameLogicException e) {
                log.warn("Random Game {} logic exception: {}", gameNumber, e.getMessage());
                break;
            }
        }

        logSimulationOutcome(gameNumber, sessionId, session);
    }

    private void logSimulationOutcome(int gameNumber, Long sessionId, GameSession session) {
        String outcome;
        if (session.isDraw()) {
            outcome = "DRAW";
        } else if (session.getWinnerId() != null) {
            outcome = "WINNER: Player " + session.getWinnerId();
        } else {
            outcome = "UNRESOLVED";
        }
        log.info("Game {} (Session ID: {}) finished. Outcome: {}",
                gameNumber, sessionId, outcome);
    }

    private int findNextEmptyCell(List<Integer> grid) {
        List<Integer> cells = IntStream.range(0, grid.size())
                .filter(i -> grid.get(i) == 0).boxed()
                .toList();
        if (cells.isEmpty()) return -1;
        // Randomly pick one of the available cells to reduce contention
        int randomIndex = (int) (Math.random() * cells.size());
        return cells.get(randomIndex);
    }

    private void verifySimulationResults(Long[] sessionIds) {
        long unfinishedGames = sessionRepository.findAllById(List.of(sessionIds)).stream()
                .filter(s -> !s.isFinished())
                .count();

        //pnp-added these two sentences for draw.
        long draw = sessionRepository.findAllById(List.of(sessionIds)).stream()
                .filter(s -> s.isDraw())
                .count();



        if (unfinishedGames == 0) {
            log.info("--- Verification  SUCCESS: All {} simulated games finished. ---", NUM_GAMES_TO_SIMULATE);
        } else {
            log.error("--- Verification FAILED: {} games remain unfinished! Concurrency issue detected. ---", unfinishedGames);
        }
        log.info("--- Verification DRAW: out of All {} simulated games {} ended in draw. ---", NUM_GAMES_TO_SIMULATE, draw);

    }
}