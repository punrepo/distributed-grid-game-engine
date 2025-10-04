# Concurrent Grid Game Engine

This project implements a backend game engine for a generalized **N×N grid type of game**, built using **Spring Boot** and **JPA**, with a primary focus on handling high concurrency through **Optimistic Locking** and a **robust retry mechanism**.

---

## 1. Prerequisites

To run this application, you will need:

- **Java 17+** (or later)
- **Apache Maven 3.x**
- **Spring Boot environment** (IDE or Command Line)

---

## 2. Setup and Running the Application

### 2.1 Configuration

The application is pre-configured to use an **in-memory H2 database** for development and testing, ensuring a fast startup and clean state on every restart.

**Configuration (application.properties):**

| Setting          | Value                    | Purpose                                   |
|------------------|--------------------------|-------------------------------------------|
| H2 Console Path  | `<path:port>/h2-console` | Allows browser access to the database     |
| JDBC URL         | `jdbc:h2:mem:gridgameDB` | Specifies the in-memory database name     |
| Database Credentials | `username=sa, password=` | Standard H2 default credentials           |

---

### 2.2 Execution

You can start the application via IDE or command line:


### 2.3  Compile and package the application
mvn clean package

### 2.4 Run the application as below (Or use the spring-boot:run command)
java -jar target/gridGame-1.0.jar


## 3. API Endpoints

All endpoints use the base path: **`/game/api/v1`**

| Method | Path                                               | Description                                                | Request Body                 | Success Status | Response Type |
|--------|----------------------------------------------------|------------------------------------------------------------|------------------------------|----------------|---------------|
| POST   | `/players`                                         | Create a new player (or return existing by name).          | Raw string (player name)     | 201 Created    | `Player`      |
| GET    | `/leaderboard`                                     | Get current leaderboard (top players).                     | —                            | 200 OK         | `List<Player>`|
| POST   | `/sessions`                                        | Create a new game session. Default grid is **3×3**.        | — (use `gridSize` query param)| 201 Created   | `GameSession` |
| GET    | `/sessions/{sessionId}`                            | Get the state of a specific game session.                  | —                            | 200 OK         | `GameSession` |
| PUT    | `/sessions/{sessionId}/join/{playerId}`            | Add a player to a session.                                 | —                            | 200 OK         | `GameSession` |
| POST   | `/sessions/{sessionId}/move`                       | Submit a move for a session.                               | `Move` DTO (JSON)            | 200 OK         | `GameSession` |

### Request/Response Details

#### Create Player
- **Endpoint:** `POST /game/api/v1/players`  
- **Body:** Raw string (not JSON key/value).  
- **Content-Type:** `text/plain`


curl -X POST "http://localhost:8080/game/api/v1/players" \
  -H "Content-Type: text/plain" \
  --data "Player-A"
  
  
201 Created → Player

#### Get Leaderboard

Endpoint: GET /game/api/v1/leaderboard

curl "http://localhost:8080/game/api/v1/leaderboard"


200 OK → List<Player>

#### Create Session (optional grid size)

Endpoint: POST /game/api/v1/sessions

Query Params: gridSize (default 3)

#### Default 3x3
```curl -X POST "http://localhost:8080/game/api/v1/sessions"```

#### Custom grid size (e.g., 3x3)
```curl -X POST "http://localhost:8080/game/api/v1/sessions?gridSize=5"```


201 Created → GameSession

#### Get Session

Endpoint: GET /game/api/v1/sessions/{sessionId}

```curl "http://localhost:8080/game/api/v1/sessions/101"```


200 OK → GameSession
404 Not Found if session does not exist.

#### Join Session

Endpoint: PUT /game/api/v1/sessions/{sessionId}/join/{playerId}

```curl -X PUT "http://localhost:8080/game/api/v1/sessions/101/join/500"```

200 OK → GameSession

#### Make Move

Endpoint: POST /game/api/v1/sessions/{sessionId}/move

Body: Move DTO

{
  "playerId": 500,
  "cellIndex": 4
}

```curl -X POST "http://localhost:8080/game/api/v1/sessions/101/move" \
  -H "Content-Type: application/json" \
  -d '{"playerId":500,"cellIndex":4}'
```

200 OK → GameSession

## 4. Database (H2 Console) Access

Once running (default port 8080), inspect data at:

  ```http://localhost:8080/h2-console```

Connection settings:

```JDBC URL: jdbc:h2:mem:gridgameDB```

```
User Name: sa
Password: (leave blank)
```

Example Queries:

-- View all concurrent games and their final version number
```SELECT ID, IS_FINISHED, WINNER_ID, VERSION FROM GAME_SESSION;```

-- View player statistics (wins, total moves)
```SELECT ID, NAME, WIN_COUNT, TOTAL_MOVES FROM PLAYER;```

## 5. Key Technical Highlights

- **Concurrency Control**: All state-mutating operations (`joinSession`, `makeMove`) utilize JPA's `@Version` field and a custom retry loop to guarantee data integrity under heavy simultaneous load.

- **Error Handling**: Business logic exceptions are handled via a custom `GameLogicException` to provide clear and client-friendly error messages to the API client.

- **Testing**: The `GameServiceConcurrencyTest.java` class provides integrated, multi-threaded testing to validate the resilience of the optimistic locking mechanism.

- **Simulation Script**: The robustness of the concurrency mechanism is validated using two methods:
  - A dedicated unit test.
  - A full runtime stress test.

## 6. **GameSimulationScript.java (Runtime Stress Test)**:
The `GameSimulationScript.java` component is a `CommandLineRunner` designed to stress-test the entire application layer. It executes automatically when the application starts.
- **Goal**: Prove that the Optimistic Locking Retry Mechanism in `GameService` works under high load.
- **Mechanism**: The script uses a fixed thread pool to simultaneously run 20 separate game sessions.
- **Conflict Generation**: Each simulated move intentionally includes a small `Thread.sleep()` delay. This delay increases the likelihood of concurrent threads attempting to read and write the same game session at the same time, forcing the system to trigger the `OptimisticLockingFailureException` and engage the retry loop.
- **Verification**: The simulation validates that all 20 games successfully complete (either in a win or a draw) and that the final Leaderboard is calculated correctly, demonstrating that the system successfully resolved all concurrency conflicts. 

