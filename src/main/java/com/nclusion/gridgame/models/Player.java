package com.nclusion.gridgame.models;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import java.io.Serializable;

/**
 * Represents a single player in the game system.
 */
@Entity
public class Player implements Serializable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(unique = true)
    private String name;

    // Player statistics
    private int wins = 0;
    private int losses = 0;
    private int draws = 0;
    private int totalMoves = 0;

    public Player() {}

    public Player(String name) {
        this.name = name;
    }

    public double getWinRatio() {
        int totalGames = wins + losses + draws;
        return totalGames > 0 ? (double) wins / totalGames : 0.0;
    }

    /**
     * Efficiency = average number of moves per win (lower is better).
     */
    public double getEfficiency() {
        return wins > 0 ? (double) totalMoves / wins : Double.MAX_VALUE;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public int getWins() { return wins; }
    public void setWins(int wins) { this.wins = wins; }
    public void incrementWins() { this.wins++; }

    public int getLosses() { return losses; }
    public void setLosses(int losses) { this.losses = losses; }
    public void incrementLosses() { this.losses++; }

    public int getDraws() { return draws; }
    public void setDraws(int draws) { this.draws = draws; }
    public void incrementDraws() { this.draws++; }

    public int getTotalMoves() { return totalMoves; }
    public void setTotalMoves(int totalMoves) { this.totalMoves = totalMoves; }
    public void incrementTotalMoves() { this.totalMoves++; }
}
