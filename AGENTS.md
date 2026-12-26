# AGENTS.md

Repository guidance for coding agents working on Naira Assistant.

## Project

Naira Assistant is a Kotlin Multiplatform / Compose Multiplatform app targeting Android and Desktop (JVM). Both apps are thin launchers; UI, navigation, theme, and future app logic live in the `:shared` module's `commonMain` source set.

## Modules

| Module | Purpose |
| --- | --- |
| `shared` | KMP library (`jvm()` and `android` targets). All screens, components, theme, navigation, resources. |
| `androidApp` | Android application. `MainActivity` enables edge-to-edge and calls `App()`. |
| `desktopApp` | Desktop launcher (`io.naira.assistant.MainKt`) calling `App()`. |

Dependency versions are centralized in `gradle/libs.versions.toml`. Key versions: Kotlin 2.5.0, Compose Multiplatform 1.13.0, Material3 1.13.0, AGP 9.5.3, Navigation Compose 2.10.0, Koog 1.5.0, SQLDelight 2.4.1, multiplatform-settings 1.3.0. Android: compileSdk/targetSdk 37 (minor 1), minSdk 26, JVM 11. Gradle wrapper 9.9.3 with a JDK 21 daemon toolchain.

## Commands

Run from the repository root (Git Bash on Windows; `gradlew.bat` works too):

- Android debug build: `./gradlew :androidApp:assembleDebug`
- Desktop run: `./gradlew :desktopApp:run`
- Desktop hot reload: `./gradlew :desktopApp:hotRun --auto`
- Android host tests: `./gradlew :shared:testAndroidHostTest`
- Desktop/JVM tests: `./gradlew :shared:jvmTest`

Android builds require `local.properties` with `sdk.dir` (machine-specific, gitignored). Configuration cache and build cache are enabled in `gradle.properties`.

## Architecture

- Entry: `App.kt` creates `ThemeManager`, wraps `AppScaffold` in `NairaAssistantTheme`.
- Root nav (`navigation/Navigation.kt`): `NavHost` starts at `Route.Splash`; `SplashScreen` navigates to `Route.Main` with `popUpTo(Route.Splash.route) { inclusive = true }`.
- `MainScreen` (`features/main/screens/MainScreen.kt`) is the app shell:
  - `ModalNavigationDrawer` holding `Drawer`.
  - Adaptive layout via `BoxWithConstraints`: `maxWidth >= 840.dp` uses `NairaNavRail` + `Scaffold`; otherwise a `Scaffold` with `Header` and `NairaBottomBar` (center mic FAB).
  - Nested `NavHost` (`MainNavHost`) hosts `Home`, `Chat`, `Recent`, `Settings`.
  - Tab navigation goes through `NavHostController.navigateToTab(tab)` with `popUpTo(graph.findStartDestination().id) { saveState = true }`, `launchSingleTop = true`, `restoreState = true`.
- `MainTab` enum (`features/main/components/MainTab.kt`) is the single source for tab route/label/icon; both nav components iterate `MainTab.entries`.
- `DrawerAction` enum (`features/main/components/Drawer.kt`) drives drawer rows; `MainScreen` currently handles only `SETTINGS`.
- Theme (`ui/theme/`): `Color.kt` light/dark palettes, `Theme.kt` `NairaAssistantTheme`, `ThemeManager.kt` `ThemeMode` (`System`/`Light`/`Dark`). `ThemeManager` persists the selected mode through `UserSettings` backed by multiplatform-settings.
- Persistence (`data/local/`):
  - SQLDelight 2.4.1 database `NairaDatabase` (package `io.naira.assistant.db`), schema at `shared/src/commonMain/sqldelight/io/naira/assistant/db/Conversation.sq` (tables `conversation`, `chat_message`; CRUD queries in `ConversationQueries`). Generated at build time into `shared/build/generated/sqldelight/` — do not commit or edit generated files.
  - `DatabaseDriverFactory` (`commonMain`) with `AndroidDatabaseDriverFactory` (`androidMain`, `AndroidSqliteDriver`, file `naira.db`) and `DesktopDatabaseDriverFactory` (`jvmMain`, `JdbcSqliteDriver`, file `naira.db` in the given directory); construct a database with `createDatabase(driverFactory)`.
  - `UserSettings` (`commonMain`) wraps `com.russhwolf.settings.Settings`; currently stores `theme_mode`. App code uses the no-arg `Settings()` factory (Android `SharedPreferences` via androidx-startup, JVM `java.util.prefs.Preferences`).
- Feature packages use `features/<feature>/screens/` and `features/<feature>/components/`. `SettingsScreen` is a thin route wrapper over `SettingsContent`.

## Conventions

- Use `MaterialTheme.colorScheme`, `MaterialTheme.typography`, and `dp`/`sp` tokens; avoid hardcoded colors in new UI.
- Reusable composables accept an optional trailing `modifier: Modifier = Modifier`.
- Apply insets explicitly for edge-to-edge: `statusBarsPadding()`, `navigationBarsPadding()`, or `WindowInsets.safeDrawing`.
- Accessibility: meaningful `contentDescription` for interactive icons, `null` for decorative icons, `selectable(role = Role.Tab)` for nav rows, minimum 48dp touch targets, and `clearAndSetSemantics` where badge text duplicates a description.
- Haptics: `LocalHapticFeedback.current.performHapticFeedback(HapticFeedbackType.ContextClick)` on menu/nav taps.
- Compose resources live in `shared/src/commonMain/composeResources/drawable/` and are referenced through generated `nairaassistant.shared.generated.resources.Res`.
- Keep UI and business logic in `commonMain`; use `expect`/`actual` only for genuinely platform-specific APIs.
- Code style: Kotlin official (`kotlin.code.style=official`), 4-space indentation.
- There is no iOS target — ignore iOS boilerplate in `README.md`.

## Known gaps

- `HomeScreen`, `ChatScreen`, `RecentScreen` are empty placeholders. Settings only exposes theme mode.
- `Route.Space` exists but is not registered in any `NavHost` and has no `MainTab` entry.
- Drawer actions other than `SETTINGS` (`CUSTOMIZE`, `PLUGINS`, `KNOWLEDGE`, `MEMORIES`, `USAGE_LIMIT`, `LOG_OUT`) currently only close the drawer.
- Mic FAB and nav rail mic item just navigate to `Chat`; no speech recognition exists.
- `koog-agents` is declared in `shared/commonMain` but unused; intended for the AI backend.
- SQLDelight schema and queries exist, but no repository/UI reads or writes conversations yet.
- Settings currently persists only theme mode; API keys and other preferences are still to be added.
- Tests cover the database schema and settings persistence; the original placeholder tests remain.

## Change verification

- Touching `commonMain`: run `./gradlew :shared:testAndroidHostTest :shared:jvmTest`.
- Build at least one app after UI/navigation changes: `./gradlew :androidApp:assembleDebug` or `./gradlew :desktopApp:run`.
- Manually check compact width (bottom bar) and expanded width (>= 840dp, nav rail) when changing the main shell.
- See `plan.md` for the roadmap and open decisions; update its checkboxes as work lands.
