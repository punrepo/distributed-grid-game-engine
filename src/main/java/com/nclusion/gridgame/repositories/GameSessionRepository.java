package com.nclusion.gridgame.repositories;

import com.nclusion.gridgame.models.GameSession;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/**
 * Repository for GameSession entity for CRUD operations.
 */
@Repository
public interface GameSessionRepository extends JpaRepository<GameSession, Long> {
}
