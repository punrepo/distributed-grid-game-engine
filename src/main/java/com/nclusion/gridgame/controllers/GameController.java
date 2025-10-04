package com.nclusion.gridgame.controllers;

import com.nclusion.gridgame.dtos.Move;
import com.nclusion.gridgame.models.GameSession;
import com.nclusion.gridgame.models.Player;
import com.nclusion.gridgame.services.GameService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Optional;

/**
 * This is the REST Controller for managing players and game sessions.
 */
@RestController
@RequestMapping("/game/api/v1")
public class GameController {

    private final GameService gameService;

    @Autowired
    public GameController(GameService gameService) {
        this.gameService = gameService;
    }

    /**
     * This creates a new player or returns an existing player if the name is in use already.This is player endpoint.
     * Call: POST /game/api/v1/players
     */
    @PostMapping("/players")
    public ResponseEntity<Player> createPlayer(@RequestBody String name) {
        if (name == null || name.trim().isEmpty()) {
            throw new GameService.GameLogicException("Player name cannot be empty.");
        }
        Player player = gameService.createPlayer(name);
        return new ResponseEntity<>(player, HttpStatus.CREATED);
    }

    /**
     * This can get the current leaderboard.This is player endpoint.
     * Call : GET /game/api/v1/leaderboard
     */
    @GetMapping("/leaderboard")
    public List<Player> getLeaderboard() {
        return gameService.getLeaderboard();
    }


    /**
     * This creates a new game session. Default grid size is 3x3.This is session endpoint.
     * POST /game/api/v1/sessions
     */
    @PostMapping("/sessions")
    public ResponseEntity<GameSession> createSession(@RequestParam(defaultValue = "3") int gridSize) {
        GameSession session = gameService.createSession(gridSize);
        return new ResponseEntity<>(session, HttpStatus.CREATED);
    }

    /**
     * This can get the state of a specific game session.This is session endpoint.
     * GET /game/api/v1/sessions/{sessionId}
     */
    @GetMapping("/sessions/{sessionId}")
    public ResponseEntity<GameSession> getSession(@PathVariable Long sessionId) {
        Optional<GameSession> session = gameService.getSession(sessionId);
        return session.map(value -> new ResponseEntity<>(value, HttpStatus.OK))
                .orElseGet(() -> new ResponseEntity<>(HttpStatus.NOT_FOUND));
    }

    /**
     * This Allows a player to join an existing session.This is session endpoint.
     * PUT /game/api/v1/sessions/{sessionId}/join/{playerId}
     */
    @PutMapping("/sessions/{sessionId}/join/{playerId}")
    public ResponseEntity<GameSession> joinSession(
            @PathVariable Long sessionId,
            @PathVariable Long playerId) {

        GameSession session = gameService.joinSession(sessionId, playerId);
        return new ResponseEntity<>(session, HttpStatus.OK);
    }

    /**
     * This submits a move to a game session.This is session endpoint.
     * POST /game/api/v1/sessions/{sessionId}/move
     */
    @PostMapping("/sessions/{sessionId}/move")
    public ResponseEntity<GameSession> makeMove(
            @PathVariable Long sessionId,
            @Valid @RequestBody Move move) {

        GameSession session = gameService.makeMove(
                sessionId,
                move.getPlayerId(),
                move.getCellIndex()
        );
        return new ResponseEntity<>(session, HttpStatus.OK);
    }

    /**
     * Handles custom GameLogicException, mapping it to HTTP 400 Bad Request.It's a Global Exception Handling.
     */
    @ExceptionHandler(GameService.GameLogicException.class)
    public ResponseEntity<String> handleGameLogicException(GameService.GameLogicException ex) {
        return new ResponseEntity<>(ex.getMessage(), HttpStatus.BAD_REQUEST);
    }

    /**
     * This handles general concurrency failures (when retries are exhausted).
     * Maps to HTTP 503 Service Unavailable or 500 Internal Server Error.
     */
    @ExceptionHandler(RuntimeException.class)
    public ResponseEntity<String> handleRuntimeException(RuntimeException ex) {
        if (ex.getMessage() != null && ex.getMessage().contains("Exhausted retries")) {
            return new ResponseEntity<>("The server is temporarily unable to process your request due to high transaction volume. Please try again.", HttpStatus.SERVICE_UNAVAILABLE);
        }
        return new ResponseEntity<>("An unexpected server error occurred: " + ex.getMessage(), HttpStatus.INTERNAL_SERVER_ERROR);
    }
}
