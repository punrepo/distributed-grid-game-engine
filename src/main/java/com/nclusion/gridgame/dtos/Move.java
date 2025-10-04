package com.nclusion.gridgame.dtos;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * Data Transfer Object (DTO) for handling incoming player move requests.
 */
public class Move {
    @NotNull(message = "Player ID is required.")
    private Long playerId;  // This is  Player ID who is attempting the move.


    @NotNull(message = "Cell index is required.")
    @Min(value = 0, message = "Cell index must be 0 or greater.")
    private Integer cellIndex; // Index (e.g. 0 to 8) of the cell where the player wants to mark

    public Move() {}

    public Long getPlayerId() {
        return playerId;
    }

    public void setPlayerId(Long playerId) {
        this.playerId = playerId;
    }

    public Integer getCellIndex() {
        return cellIndex;
    }

    public void setCellIndex(Integer cellIndex) {
        this.cellIndex = cellIndex;
    }
}
