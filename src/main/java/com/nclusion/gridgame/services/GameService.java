package com.nclusion.gridgame.services;

import com.nclusion.gridgame.models.GameSession;
import com.nclusion.gridgame.models.Player;
import com.nclusion.gridgame.repositories.GameSessionRepository;
import com.nclusion.gridgame.repositories.PlayerRepository;
import jakarta.transaction.Transactional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
public class GameService {
    private static final Logger log = LoggerFactory.getLogger(GameService.class);
    private static final int MAX_RETRIES = 5;
    private final PlayerRepository playerRepository;
    private final GameSessionRepository sessionRepository;

    @Autowired
    public GameService(PlayerRepository playerRepository, GameSessionRepository sessionRepository) {
        this.playerRepository = playerRepository;
        this.sessionRepository = sessionRepository;
    }

    @Transactional
    public Player createPlayer(String name) {
        // Find existing player or create a new one
        return playerRepository.findByName(name)
                .orElseGet(() -> playerRepository.save(new Player(name)));
    }

    @Transactional
    public GameSession createSession(int gridSize) {
        GameSession session = new GameSession();
        session.initializeGrid(gridSize);
        return sessionRepository.save(session);
    }

    @Transactional
    public Optional<GameSession> getSession(Long sessionId) {
        return sessionRepository.findById(sessionId);
    }

    /**
     * Attempts to add a player to a session, handling Optimistic Locking failures.
     */
    @Transactional
    public GameSession joinSession(Long sessionId, Long playerId) {
        for (int retry = 0; retry < MAX_RETRIES; retry++) {
            try {
                return attemptJoinSession(sessionId, playerId);
            } catch (OptimisticLockingFailureException e) {
                if (retry == MAX_RETRIES - 1) {
                    log.error("Failed to join session {} after {} retries for player {} .", sessionId, MAX_RETRIES, playerId);
                    throw new RuntimeException("Session could not be joined  as per high concurrency. Please try again.", e);
                }
                log.warn("Optimistic lock failure on joining session {}. Retrying...", sessionId);
                // Added this slight pause to allow other transactions to complete
                try { Thread.sleep(50 * (retry + 1)); } catch (InterruptedException ie) { Thread.currentThread().interrupt(); }
            }
        }
        throw new RuntimeException("Exhausted all retries while attempting to join session.");
    }

    private GameSession attemptJoinSession(Long sessionId, Long playerId) {
        // Fetch fresh copy of the session (read operation for optimistic locking)
        GameSession session = sessionRepository.findById(sessionId)
                .orElseThrow(() -> new GameLogicException("Session not found."));

        if (session.isFinished()) {
            throw new GameLogicException("Game has already finished.");
        }

        if (session.getPlayers().size() >= 2) {
            if (!session.getPlayers().stream().anyMatch(p -> p.getId().equals(playerId))) {
                throw new GameLogicException("Session is full.");
            } else {
                return session; // Player already in session
            }
        }

        Player player = playerRepository.findById(playerId)
                .orElseThrow(() -> new GameLogicException("Player not found."));

        // Add player and save (write operation, which checks the @Version)
        if (!session.getPlayers().contains(player)) {
            session.getPlayers().add(player);
            if (session.getPlayers().size() == 2) {
                session.setCurrentPlayerIndex(0); //the first player.
            }
            return sessionRepository.save(session);
        }
        return session;
    }


    /**
     * This submits a move by a player. It uses a retry loop to handle concurrent Optimistic Locking failures.
     */
    @Transactional
    public GameSession makeMove(Long sessionId, Long playerId, Integer cellIndex) {
        for (int retry = 0; retry < MAX_RETRIES; retry++) {
            try {
                return attemptMove(sessionId, playerId, cellIndex);
            } catch (OptimisticLockingFailureException e) {
                // This is the expected behavior under high concurrency.
                if (retry == MAX_RETRIES - 1) {
                    log.error("Failed to make move in session {} for player {} after {} retries.", sessionId, playerId, MAX_RETRIES);
                    throw new RuntimeException("Could not submit move due to high concurrency. Please try again.", e);
                }
                log.warn("Optimistic lock failure on move in session {}. Retrying...", sessionId);
                // Backoff delay to allow the competing transaction to commit
                try { Thread.sleep(50 * (retry + 1)); } catch (InterruptedException ie) { Thread.currentThread().interrupt(); }
            }
        }
        throw new RuntimeException("Exhausted retries while attempting to make move.");
    }

    private GameSession attemptMove(Long sessionId, Long playerId, Integer cellIndex) {
        // Fetch fresh copy of the session (read operation for optimistic locking)
        GameSession session = sessionRepository.findById(sessionId)
                .orElseThrow(() -> new GameLogicException("Session not found."));

        if (session.isFinished()) {
            throw new GameLogicException("Game is already finished.");
        }

        List<Player> players = session.getPlayers();
        if (players.size() != 2) {
            throw new GameLogicException("Game requires exactly TWO players to start.");
        }

        Player currentPlayer = players.get(session.getCurrentPlayerIndex());
        if (!currentPlayer.getId().equals(playerId)) {
            throw new GameLogicException(String.format("It is not player %d's turn. It is %d's turn.", playerId, currentPlayer.getId()));
        }

        int gridSizeSquared = session.getGridSize() * session.getGridSize();
        if (cellIndex == null || cellIndex < 0 || cellIndex >= gridSizeSquared) {
            throw new GameLogicException("Invalid cell index.");
        }

        if (session.getGrid().get(cellIndex) != 0) {
            throw new GameLogicException("Cell is already occupied.");
        }

        List<Integer> newGrid = session.getGrid();
        newGrid.set(cellIndex, playerId.intValue());
        session.setGrid(newGrid);

        // Update player total moves
        currentPlayer.incrementTotalMoves();
        playerRepository.save(currentPlayer);

        // 4. Check Outcome
        if (checkForWin(session, playerId)) {
            session.setFinished(true);
            session.setWinnerId(playerId);
            updatePlayerStats(players, playerId, true, false);
        } else if (!newGrid.contains(0)) {
            session.setFinished(true);
            session.setDraw(true);
            updatePlayerStats(players, null, false, true);
        } else {
            session.setCurrentPlayerIndex((session.getCurrentPlayerIndex() + 1) % players.size());
        }

        return sessionRepository.save(session); // Save session (increments @Version)
    }

    private boolean checkForWin(GameSession session, Long playerId) {
        int size = session.getGridSize();
        int targetValue = playerId.intValue();
        List<Integer> grid = session.getGrid();

        // Check rows and columns
        for (int i = 0; i < size; i++) {
            boolean rowWin = true;
            boolean colWin = true;
            for (int j = 0; j < size; j++) {
                if (grid.get(i * size + j) != targetValue) {
                    rowWin = false;
                }
                if (grid.get(j * size + i) != targetValue) {
                    colWin = false;
                }
            }
            if (rowWin || colWin) return true;
        }

        // Check main diagonal (top-left to bottom-right)
        boolean mainDiagWin = true;
        for (int i = 0; i < size; i++) {
            if (grid.get(i * size + i) != targetValue) {
                mainDiagWin = false;
                break;
            }
        }
        if (mainDiagWin) return true;

        // Check anti-diagonal (top-right to bottom-left)
        boolean antiDiagWin = true;
        for (int i = 0; i < size; i++) {
            if (grid.get(i * size + (size - 1 - i)) != targetValue) {
                antiDiagWin = false;
                break;
            }
        }
        return antiDiagWin;
    }

    private void updatePlayerStats(List<Player> players, Long winnerId, boolean isWin, boolean isDraw) {
        players.forEach(p -> {
            if (isWin) {
                if (p.getId().equals(winnerId)) {
                    p.incrementWins();
                } else {
                    p.incrementLosses();
                }
            } else if (isDraw) {
                p.incrementDraws();
            }
            playerRepository.save(p);
        });
    }


    /**
     * Returns the top 3 players based on win count (primary) or efficiency (secondary).
     */
    public List<Player> getLeaderboard() {
        // Fetch all players and sort using a custom comparator
        List<Player> allPlayers = playerRepository.findAll();

        return allPlayers.stream()
                .sorted((p1, p2) -> {
                    int winCompare = Integer.compare(p2.getWins(), p1.getWins());
                    if (winCompare != 0) {
                        return winCompare;
                    }

                    return Double.compare(p1.getEfficiency(), p2.getEfficiency());
                })
                .limit(3)
                .collect(Collectors.toList());
    }

    /**
     * Custom unchecked exception for game logic errors.
     * The Controller can map this to  HTTP-400 : Bad Request response.
     */
    public static class GameLogicException extends RuntimeException {
        public GameLogicException(String message) {
            super(message);
        }
    }
}
