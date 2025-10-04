package com.nclusion.gridgame.models;

import jakarta.persistence.*;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * Represents a single game session instance (e.g., one 3x3 match).
 * The @Version field is critical for implementing Optimistic Locking.
 */
@Entity
public class GameSession implements Serializable {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // This is CRITICAL for Optimistic Locking.
    // Note: JPA/Hibernate automatically manages this field, incrementing it on every update.
    @Version
    private Long version;

    private int gridSize;
    private int currentPlayerIndex = 0; // Index into the 'players' list

    private boolean isFinished = false;
    private boolean isDraw = false;

    private Long winnerId; // ID of the winning player


    @ElementCollection(fetch = FetchType.EAGER)
    private List<Integer> grid; // Handles grid state: This is a List of cell values (0 => empty, Player ID => occupied)

    @ManyToMany(fetch = FetchType.EAGER)
    private List<Player> players = new ArrayList<>(2); // Players in the session

    public GameSession() {}

    /**
     * Initializes the grid to a list of zeros (empty cells).
     * @param size The size of the grid (e.g., 3 for 3x3).
     */
    public void initializeGrid(int size) {
        this.gridSize = size;
        this.grid = IntStream.range(0, size * size)
                .mapToObj(i -> 0) // Initialize all cells to 0 (empty)
                .collect(Collectors.toList());
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Long getVersion() { return version; }
    public void setVersion(Long version) { this.version = version; }

    public int getGridSize() { return gridSize; }
    public void setGridSize(int gridSize) { this.gridSize = gridSize; }

    public int getCurrentPlayerIndex() { return currentPlayerIndex; }
    public void setCurrentPlayerIndex(int currentPlayerIndex) { this.currentPlayerIndex = currentPlayerIndex; }

    public boolean isFinished() { return isFinished; }
    public void setFinished(boolean finished) { isFinished = finished; }

    public boolean isDraw() { return isDraw; }
    public void setDraw(boolean draw) { isDraw = draw; }

    public Long getWinnerId() { return winnerId; }
    public void setWinnerId(Long winnerId) { this.winnerId = winnerId; }

    public List<Integer> getGrid() { return grid; }
    public void setGrid(List<Integer> grid) { this.grid = grid; }

    public List<Player> getPlayers() { return players; }
    public void setPlayers(List<Player> players) { this.players = players; }
}