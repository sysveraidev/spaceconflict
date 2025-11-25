# Space Conflict Java

A cross-platform multiplayer game inspired by the classic Asteroids arcade title.  
The project is organised as a multi-module Gradle build with Java-based server and client components sharing core game logic.

# How to Start

From project root, 
start the server in one terminal: ./gradlew :server:run (defaults to port 5000, tick rate 60).

Start the client in another terminal (defaults to localhost:5000 and a random name): ./gradlew :client:run --args="localhost 5000 YourName".

Want the lightweight console client instead? ./gradlew :client:run -PmainClass=com.spaceconflict.client.SpaceConflictClient --args="localhost 5000"; 

press Enter to disconnect.

Requirements: Java 17+; Gradle wrapper will fetch JavaFX dependencies (or point JAVAFX_HOME to a local SDK if running offline).


## High-level Architecture

- **Authoritative server** (`server` module) maintains the world state, processes player input, runs physics, and broadcasts state snapshots at a fixed tick rate (target 60 Hz).  
- **Client application** (`client` module) renders the game scene, collects user input, performs client-side prediction for smooth motion, and reconciles against the server snapshots.  
- **Shared library** (`shared` module) hosts reusable game model classes, serialization utilities, and the networking protocol definitions used by both server and client.

### Networking

- Communication uses TCP sockets via Java NIO, enabling cross-platform deployment without native dependencies.
- Messages are expressed as compact JSON payloads with explicit message types (`JOIN_REQUEST`, `INPUT_UPDATE`, `STATE_SNAPSHOT`, `PING`, `PONG`, etc.).
- Each client keeps an open connection with the server. The server multiplexes incoming messages, validates them, and relays authoritative updates.
- Maximum concurrent players: 10. Beyond the limit, incoming connections receive a rejection message.

### Game Loop

- Server: fixed timestep loop (60 updates per second) handling input queue processing, physics integration (ship thrust, rotation, projectile motion, asteroid dynamics), collision detection, and snapshot broadcasting.
- Client: rendering loop synchronized with display refresh (using JavaFX `AnimationTimer`), interpolating between authoritative snapshots while applying client-side prediction for the local ship.

### Persistence and Scalability

- In-memory server state is sufficient for the initial implementation. AWS resources can be introduced later for deployment or persistent leaderboards if necessary.
- The architecture supports containerized deployment (Docker) and can be hosted on AWS EC2 or ECS.

### Cross-platform Support

- Java 17 LTS as the baseline runtime ensures availability on Windows, macOS (including Apple Silicon), and Linux.
- JavaFX handles 2D rendering with hardware acceleration across the target platforms.

## Planned Modules

```
spaceconflictjava
├── shared
│   └── src/main/java/... (game model, DTOs, protocol)
├── server
│   └── src/main/java/... (authoritative game server)
└── client
    └── src/main/java/... (desktop client with JavaFX UI)
```

Gradle wrapper will be provided for consistent builds.

## Next Steps

1. Bootstrap Gradle multi-project structure with wrapper scripts.
2. Implement shared game model classes and protocol messages.
3. Build networking layer: NIO server, client connector, message dispatcher.
4. Develop server-side game loop and basic asteroid/ship logic.
5. Implement JavaFX client rendering and input handling.
6. Add lightweight lobby UI, connection management, and matchmaking for up to 10 players.
7. Package run scripts for all platforms and provide deployment documentation.

## Development Requirements

- Java 17 (or newer LTS).
- Gradle 8+ (wrapper supplied).
- Apache Maven 3.8+ (multi-module build).
- Optional: Docker for containerized deployment and AWS CLI tools for remote hosting.

## Building and Running

- **With Gradle**
  - Generate wrapper: Install Gradle locally and run `gradle wrapper` at the project root to create `./gradlew`. (The wrapper could not be generated in this environment because Gradle is not available.)
  - Compile everything: `./gradlew build`
  - Run the server: `./gradlew :server:run`
  - Run the desktop client: `./gradlew :client:run`

- **With Maven**
  - Build all modules: `mvn clean install`
  - Launch the server: `mvn -pl server exec:java`
  - Launch the desktop client: `mvn -pl client javafx:run`

Each command should be invoked from the project root.  
When packaging for distribution, supply JVM options such as `-Xmx512m` as needed.

## Project Status

Initial scaffolding is in place: shared models, network message definitions, and basic server/client networking loops. The authoritative simulation, collision handling, rendering logic, and gameplay systems still need to be implemented.

## License

OpenSource MIT.
