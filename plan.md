# Naira Assistant — Implementation Plan

## Objective

Deliver a working personal AI assistant across Android and Desktop on top of the existing Compose Multiplatform shell: AI chat, conversation history, voice input, and the drawer/settings features.

## Baseline (already implemented)

- Kotlin Multiplatform project targeting Android and Desktop (JVM) with shared Compose UI.
- Splash screen and root navigation to the main shell.
- Adaptive main shell: drawer, header, bottom bar with center mic FAB (compact) and nav rail (>= 840dp), four tabs (`Home`, `Chat`, `Recent`, `Settings`).
- Material3 light/dark palette with runtime `ThemeMode` switch in Settings, persisted via multiplatform-settings.
- SQLDelight local database (`NairaDatabase`: `conversation` and `chat_message` tables, CRUD queries) with Android and Desktop drivers.
- Drawer, header, bottom bar, and nav rail components with accessibility and haptic handling.

## Target structure

New code goes under `shared/src/commonMain/kotlin/io/naira/assistant/`:

```text
app/
  core/            # NEW: AppContainer/DI, persistence abstraction, result/error types
  data/            # NEW: repositories, local storage, AI service
  domain/          # NEW: Conversation, ChatMessage, ChatRole, etc.
  features/
    chat/          # screens/, components/, ChatViewModel
    home/
    recent/
    settings/
    ...
```

State holders should be ViewModels or plain state holders in `commonMain` (`androidx.lifecycle:lifecycle-viewmodel-compose` is already a dependency). Keep platform-specific code behind small interfaces with `expect`/`actual` implementations.

## Phases

### Phase 0 — Foundation

- [ ] Remove `Route.Space` or register a real screen for it (see open decisions).
- [ ] Move inline user-facing strings to Compose resources (`composeResources/values/strings.xml`).
- [x] Introduce an `AppContainer` created in `App()` and passed down; owns `ThemeManager`, repositories, and the AI service.
- [x] Add a multiplatform key-value persistence abstraction and persist `ThemeMode` across restarts.
- [x] Add SQLDelight local database with `conversation`/`chat_message` schema and Android/Desktop drivers.
- [ ] Unify `ThemeMode` default restoration with the splash flow if needed.

Verification: `./gradlew :shared:testAndroidHostTest :shared:jvmTest` and `./gradlew :androidApp:assembleDebug`.

### Phase 1 — Chat MVP (multi-provider AI layer)

- [x] Domain models: `ChatRole` (User/Assistant/System), `ChatMessage` (id, role, content, timestamp), `Conversation` (id, title, messages, createdAt, updatedAt).
- [x] `ChatRepository` interface with an in-memory implementation first.
- [x] Provider-agnostic AI layer (replaced initial Koog wrapper): codecs encode/decode requests, responses, streaming events, tool calls, usage, errors, and model catalogs for OpenAI, Google Gemini, OpenRouter, Grok/xAI, Groq, Meta Llama, and TokensBD.
- [x] `ChatViewModel` with states for empty, loading, streaming, and error; supports sending, cancelling, and retrying.
- [x] `ChatScreen` UI: message list (`LazyColumn` with auto-scroll), composer with send button, streaming/loading indicator, empty state, error/retry.
- [x] Multi-provider API-key/model/base-URL configuration in Settings, persisted per provider.
- [x] Unit tests for `ChatViewModel`/repository using a fake agent, codec tests, and local-HTTP transport tests; no external network calls in tests.

### Phase 2 — Persistence, Home, and Recent

- [x] Persist conversations locally using the SQLDelight `NairaDatabase` (schema already in place — confirm engine and migrations).
- [ ] Chat loads/saves the active conversation; auto-title from the first user prompt. (Loads/saves latest conversation; auto-titling not done.)
- [ ] `RecentScreen`: list conversations, search, rename, delete; tapping one opens `Chat` for that conversation.
- [ ] Add an optional conversation id argument to the `Chat` route.
- [ ] `HomeScreen`: greeting, recent conversations, quick prompts, CTA to chat/mic.
- [ ] Tests for storage serialization and repository behavior.

### Phase 3 — Voice input

- [ ] Define a `SpeechRecognizer` interface in `commonMain` with platform implementations.
- [ ] Android: `SpeechRecognizer` integration, `RECORD_AUDIO` permission in the manifest and runtime request.
- [ ] Desktop: decide on recording/STT support or hide/disable the mic affordance with explanatory feedback.
- [ ] Wire mic FAB and nav rail mic item to open `Chat` and start listening; insert transcript into the composer; handle permission denied and unavailable states.

### Phase 4 — Drawer features and Space

- [ ] `CUSTOMIZE`: assistant name/persona/system prompt settings.
- [ ] `PLUGINS`: enable/configure Koog tools/function calling.
- [ ] `KNOWLEDGE`: attach notes/documents to prompt context.
- [ ] `MEMORIES`: store and delete long-term facts included in the system prompt.
- [ ] `USAGE_LIMIT`: local request/token counters and display.
- [ ] `LOG_OUT`: implement only if accounts/auth are added; otherwise remove or hide the row.
- [ ] `Space`: define and implement the destination; decide whether it becomes a fifth `MainTab` (note `NairaBottomBar` currently hardcodes a spacer at tab index 2 assuming four tabs + center mic).
- [ ] Header notifications badge: connect to real reminder data or remove the badge surface until the feature exists.

### Phase 5 — Quality and release

- [ ] Replace placeholder tests; add Compose UI tests for navigation shell and chat flows.
- [ ] Accessibility audit (TalkBack labels, touch targets, contrast) in light and dark themes.
- [ ] Verify layout at compact width and expanded width (>= 840dp).
- [ ] Configure release packaging: Android minify/proguard and desktop native distributions.
- [ ] Update `README.md` and `AGENTS.md` as features land.

## Open decisions

1. **AI provider and credentials**: 7 providers are implemented (OpenAI, Gemini, OpenRouter, Grok, Groq, Meta, TokensBD) with per-provider keys stored in `UserSettings`; pending: model listing UI, tool-calling UI, secure key storage.
2. **Conversation storage**: SQLDelight is wired in; confirm it as the storage engine and decide on migrations and local-only vs sync.
3. **Desktop voice input**: whether to implement recording/STT or make mic Android-only initially.
4. **What "Space" is**: its purpose and whether it becomes a top-level tab.
5. **Accounts**: whether authentication/log out is in scope; no auth exists today.

## Verification per milestone

- Run shared tests on both targets: `./gradlew :shared:testAndroidHostTest :shared:jvmTest`
- Build apps: `./gradlew :androidApp:assembleDebug` and `./gradlew :desktopApp:run`
- Manual smoke check: splash → main, tab switches preserve state, drawer actions, theme switch, compact and expanded layouts.
