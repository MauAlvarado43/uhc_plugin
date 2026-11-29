# Development & Testing

This guide covers the development workflow, build automation, and testing protocols for UHC Nopal.

## Requirements

- **Java 25** or newer (required by Paper 26.x). Install it from [Adoptium](https://adoptium.net/) and set `JAVA_HOME` to its folder.
- **Maven is not required**: the project includes the Maven Wrapper (`mvnw` / `mvnw.cmd`), which downloads the right Maven version automatically.

## Build System

The project targets **Paper 26.3** (`paper-api` version in `pom.xml`).

```powershell
.\mvnw.cmd clean package   # Windows
./mvnw clean package       # Linux / macOS
```

The output JAR is located in the `target/` directory. The plugin version in `plugin.yml` is taken from `pom.xml` automatically.

## Automation Scripts

Found in the `bin/` directory (PowerShell), these scripts automate the local testing environment:

- `setup.ps1`: Downloads the latest stable Paper 26.3 build (checksum verified) and the optional plugins (TAB, SkinsRestorer, PlaceholderAPI) into `test-server/`.
- `build.ps1`: Bumps the version (`-versionType major|minor|patch|none`) and builds the JAR.
- `run.ps1`: Copies the latest JAR into `test-server/plugins/` and starts the server.
- `start.ps1`: Runs setup, build and run in sequence.
- `test.ps1`: Runs the whole test suite.

All scripts check that Java 25+ is available and stop with a clear message otherwise.

## Testing Strategy

Tests use **JUnit 6**, **AssertJ** and **[MockBukkit](https://github.com/MockBukkit/MockBukkit)**, a simulated Paper server.

```powershell
.\bin\test.ps1
# or
.\mvnw.cmd test
```

Reports are written to `target/surefire-reports/`.

### Unit tests

Plain Java tests for models and managers (`UHCPlayer`, `UHCTeam`, `TeamManager`, `PlayerManager`, `GameStats`, spawn algorithm).

### Integration tests (`src/test/java/vch/uhc/integration`)

Each test boots a simulated server, loads the plugin and drives real situations:

- **Lifecycle**: start, double start, pause/resume clock, reset between games, win condition, mid-game joiners.
- **Combat**: melee and arrows blocked during the agreement, PvP afterwards, Ironman status.
- **Death**: no items lost with a full inventory, respawn protection effects.
- **Menu**: clicks on the player's own inventory are ignored, locked settings during a game, cancel confirmation, time normalization, settings persisted.
- **Persistence**: backup round trip, disabled recipes persisted, corrupt `settings.json`.

Tips when writing new integration tests:

- Use `player.simulateDamage(...)` (not `damage(...)`): only the former fires damage events.
- MockBukkit does not implement `player.spigot().respawn()`; call `player.respawn()` in the test instead.
- The `paper-api` build in `pom.xml` must match the one MockBukkit was built for (see MockBukkit's `gradle.properties` for its release). When upgrading MockBukkit, update `paper.version` too.

### Continuous Integration

`.github/workflows/ci.yml` runs `./mvnw verify` (build + all tests) on every push and pull request. The release workflow also runs the tests before publishing a JAR.

## Troubleshooting

- **`Java 25 or newer is required`**: set `JAVA_HOME` to a JDK 25 installation.
- **`MockBukkit / MC version mismatch`** in tests: `paper.version` does not match the MockBukkit release (see above).
- **Hot Reloading**: While we support `/uhc reload` for config files, it is recommended to use a full server restart when modifying core Java logic to avoid classloader leaks.
