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

Dependency versions are centralized in `gradle/libs.versions.toml`. Key versions: Kotlin 2.5.0, Compose Multiplatform 1.13.0, Material3 1.13.0, AGP 9.5.3, Navigation Compose 2.10.0, Ktor 3.3.3, kotlinx.serialization 1.10.0, SQLDelight 2.4.1, multiplatform-settings 1.3.0. Android: compileSdk/targetSdk 37 (minor 1), minSdk 26, JVM 11. Gradle wrapper 9.9.3 with a JDK 21 daemon toolchain.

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
- Root nav (`navigation/Navigation.kt`): `NavHost` starts at `Route.Splash`; `SplashScreen` navigates to `Route.Main` with `popUpTo(Route.Splash.route) { inclusive = true }`. `Route.Customize` is also a root-level destination (independent full-screen, outside the tab shell), opened from the drawer via the `MainScreen` `onOpenCustomize` callback.
- `MainScreen` (`features/main/screens/MainScreen.kt`) is the app shell:
  - `ModalNavigationDrawer` holding `Drawer`.
  - Adaptive layout via `BoxWithConstraints`: `maxWidth >= 840.dp` uses `NairaNavRail` + `Scaffold`; otherwise a `Scaffold` with `Header` and `NairaBottomBar` (center mic FAB).
  - Nested `NavHost` (`MainNavHost`) hosts `Home`, `Chat`, `Recent`, `Settings`.
  - Tab navigation goes through `NavHostController.navigateToTab(tab)` with `popUpTo(graph.findStartDestination().id) { saveState = true }`, `launchSingleTop = true`, `restoreState = true`.
- `MainTab` enum (`features/main/components/MainTab.kt`) is the single source for tab route/label/icon; both nav components iterate `MainTab.entries`.
- `DrawerAction` enum (`features/main/components/Drawer.kt`) drives drawer rows; `MainScreen` handles `CUSTOMIZE` (invokes `onOpenCustomize` → root `Route.Customize`) and `SETTINGS` (navigates to the Settings tab).
- Theme (`ui/theme/`): `Color.kt` light/dark palettes, `Theme.kt` `NairaAssistantTheme`, `ThemeManager.kt` `ThemeMode` (`System`/`Light`/`Dark`). `ThemeManager` persists the selected mode through `UserSettings` backed by multiplatform-settings.
- Persistence (`data/local/`):
  - SQLDelight 2.4.1 database `NairaDatabase` (package `io.naira.assistant.db`), schema at `shared/src/commonMain/sqldelight/io/naira/assistant/db/Conversation.sq` (tables `conversation`, `chat_message`; CRUD queries in `ConversationQueries`). Generated at build time into `shared/build/generated/sqldelight/` — do not commit or edit generated files.
  - `DatabaseDriverFactory` (`commonMain`) with `AndroidDatabaseDriverFactory` (`androidMain`, `AndroidSqliteDriver`, file `naira.db`) and `DesktopDatabaseDriverFactory` (`jvmMain`, `JdbcSqliteDriver`, file `naira.db` in the given directory); construct a database with `createDatabase(driverFactory)`.
  - `UserSettings` (`commonMain`) wraps `com.russhwolf.settings.Settings`; stores `theme_mode`, `ai_provider_id`, and per-provider `ai_api_key_<id>`, `ai_model_<id>`, `ai_base_url_<id>` (with legacy `openai_api_key` still read/written for OpenAI). App code uses the no-arg `Settings()` factory (Android `SharedPreferences` via androidx-startup, JVM `java.util.prefs.Preferences`).
- App container: `AppContainer` (`app/AppContainer.kt`) holds `userSettings`, `chatRepository`, and an `AiProviderRegistry`; exposes `providerConfig()`, `saveProviderConfig()`, and `createChatAgent()`. `rememberAppContainer()` is an `expect` composable implemented in `androidMain` (`AndroidDatabaseDriverFactory`) and `jvmMain` (`DesktopDatabaseDriverFactory`, storage dir `~/.naira-assistant`). `App()` creates one container and passes it through `AppScaffold` → `MainScreen` → `ChatScreen` / `SettingsScreen`.
- AI layer (`ai/`): provider-agnostic models in `core/AiTypes.kt` (`AiChatRequest`, `AiMessage`, `AiTool`, `AiChatResponse`, `AiStreamEvent`, `AiUsage`, `AiModelInfo`, `AiProviderConfig`, etc.), contracts in `core/AiCodec.kt` (`AiCodec`, `AiClient`, `AiProvider`), `core/AiStreamAccumulator.kt` reconstructs a full response from stream events, and `util/` has JSON helpers, `SseParser`, and URL utilities. `compatible/openai/OpenAiCompatibleCodec.kt` + `OpenAiCompatibleClient.kt` implement the OpenAI Chat Completions wire format (requests, responses, SSE chunks, tool calls, usage, errors, model catalogs) and `OpenAiCompatibleProvider.kt` is the reusable provider base. Providers: `compatible/openai/OpenAiProvider.kt`, `compatible/gemini/GeminiProvider.kt` + `GeminiCodec.kt` (strips `models/` prefix), `compatible/openrouter/OpenRouterProvider.kt` + `OpenRouterCodec.kt` (rich model catalog), and `providers/{grok,groq,tokensbd}/…Provider.kt`; `providers/meta/MetaCodec.kt` handles Meta Llama's native `completion_message`/SSE-event response shape (still OpenAI-style requests with `max_completion_tokens`). `registry/AiProviderRegistry.kt` lists all providers (default `openai`). `agent/ChatAgent.kt` defines `ChatAgent` and `ProviderChatAgent` (maps chat history to `AiChatRequest`, emits text deltas, throws `AiProviderException` on stream errors). Transport uses Ktor `HttpClient` (OkHttp engine on Android/JVM); `shared` depends on Ktor core + OkHttp and kotlinx-serialization-json (Koog was removed).
- Chat feature (`features/chat/`):
  - Models in `model/ChatModels.kt` (`ChatRole`, `ChatMessage`, `Conversation`); `ChatRepository` interface in `data/ChatRepository.kt` with `SqlDelightChatRepository` (SQLDelight + `Flow` queries) and `InMemoryChatRepository` (fallback/previews).
  - `ChatViewModel` (plain state holder, created with `remember(container)`, not androidx `ViewModel`) exposes `StateFlow<ChatUiState>` (`messages`, `draft`, `isSending`, `isStreaming`, `error`, `activeConversationId`); `start()` loads latest or creates a conversation, observes messages, `send()` persists the user message and streams the assistant reply, `stop()`/`retry()` supported. It takes `createAgent: (AiProviderConfig) -> ChatAgent` and `getProviderConfig: () -> AiProviderConfig`; missing API key produces `missingApiKeyError(providerName)`.
  - UI in `screens/ChatScreen.kt` plus `components/ChatMessageList.kt` (auto-scrolling bubbles, empty state), `components/ChatComposer.kt` (send/stop, IME send action), `components/ChatErrorBanner.kt`. No API key for the active provider shows an `ApiKeyPrompt` button linking to Settings.
  - `SettingsScreen` lists all providers (FilterChip row), and edits/persists per-provider API key (password-masked), model (with suggestion chips), and optional base URL; Save stores the selected provider as active.
- Feature packages use `features/<feature>/screens/` and `features/<feature>/components/`. `CustomizeScreen` (`features/customize/screens/CustomizeScreen.kt`) has a `TopAppBar` with a back button (`onBack` → `navController.popBackStack()`) and a "Theme" item whose subtitle is the current `ThemeMode` label; tapping it opens `ThemePickerDialog` with System/Light/Dark radio options that call `ThemeManager` through `onThemeModeChange`.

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

- `HomeScreen`, `RecentScreen` are empty placeholders. Settings currently exposes AI provider/API key/model/base URL (theme switching lives in `CustomizeScreen`).
- `Route.Space` exists but is not registered in any `NavHost` and has no `MainTab` entry.
- Drawer actions other than `CUSTOMIZE` and `SETTINGS` (`PLUGINS`, `KNOWLEDGE`, `MEMORIES`, `USAGE_LIMIT`, `LOG_OUT`) currently only close the drawer.
- `CustomizeScreen` currently contains only the Theme item.
- Chat currently supports a single active conversation (latest or newly created); conversation list/switching, auto-titling, and message edit/delete are not implemented. `RecentScreen` is empty.
- Mic FAB and nav rail mic item just navigate to `Chat`; no speech recognition exists.
- Chat supports 7 providers (OpenAI, Google Gemini, OpenRouter, Grok/xAI, Groq, Meta Llama, TokensBD) via OpenAI-compatible and Meta-native codecs; tools/function calling are encoded/decoded by the codecs but not yet surfaced in the chat UI. API keys/models/base URLs are stored in plain text in `UserSettings` (multiplatform-settings).
- `AppContainer` is created in `rememberAppContainer()` and not closed on app exit.
- Tests cover AI codecs/providers, chat ViewModel/repository behavior, per-provider settings, and the database schema; `AiClientTransportTest` (jvmTest) exercises the real HTTP client against a local `HttpServer` (no external network calls). Placeholder tests remain.

## Change verification

- Touching `commonMain`: run `./gradlew :shared:testAndroidHostTest :shared:jvmTest`.
- Build at least one app after UI/navigation changes: `./gradlew :androidApp:assembleDebug` or `./gradlew :desktopApp:run`.
- Manually check compact width (bottom bar) and expanded width (>= 840dp, nav rail) when changing the main shell.
- See `plan.md` for the roadmap and open decisions; update its checkboxes as work lands.
