# GIDEON

**GIDEON** is an Android assistant and device companion written in Kotlin. The Android application provides the interface, voice capture and playback, local command handling, device integrations, conversation storage, and workspace rendering. A separately hosted backend provides the main conversational intelligence, streaming responses, cloud speech services, and workspace events.

> **Repository status:** This README documents the code currently present on the `main` branch. The repository snapshot has missing Android resources, missing referenced classes, and unresolved source/dependency mismatches. A clean build is therefore **not currently verified**. See [Known repository gaps](#known-repository-gaps-and-build-readiness) before attempting to build or release the app.

- **Repository:** [Alexsco-Official/GIDEON](https://github.com/Alexsco-Official/GIDEON)
- **Application ID:** `com.gideon.bridge`
- **Namespace:** `com.gideon.bridge`
- **Primary language:** Kotlin
- **Android minimum SDK:** 26 (Android 8.0)
- **Compile SDK:** 34
- **Target SDK:** 34
- **Version in Gradle:** `1.0` (`versionCode` 1)
- **Default branch reviewed:** `main`

---

## Contents

- [What GIDEON is](#what-gideon-is)
- [Feature overview](#feature-overview)
- [Architecture](#architecture)
- [Voice pipeline](#voice-pipeline)
- [Message and backend pipeline](#message-and-backend-pipeline)
- [Commands and Android actions](#commands-and-android-actions)
- [Workspaces and structured content](#workspaces-and-structured-content)
- [Memory and local data](#memory-and-local-data)
- [Android integrations and permissions](#android-integrations-and-permissions)
- [Technology stack](#technology-stack)
- [Repository structure](#repository-structure)
- [Source file guide](#source-file-guide)
- [Build and development setup](#build-and-development-setup)
- [Release signing](#release-signing)
- [Privacy and security notes](#privacy-and-security-notes)
- [Known repository gaps and build readiness](#known-repository-gaps-and-build-readiness)
- [Testing](#testing)
- [Development guidance](#development-guidance)
- [Author and licence](#author-and-licence)

---

## What GIDEON is

GIDEON is designed as a hybrid Android assistant. It combines local Android functionality with services hosted outside the application.

The Android application is responsible for:

- Capturing microphone audio and detecting the wake phrase.
- Running local Vosk speech recognition.
- Comparing local transcription with a time-limited cloud transcription request.
- Speaking responses through Android Text-to-Speech, with an optional server-generated voice.
- Handling a defined set of device commands locally.
- Dispatching supported Android actions such as SMS, calendar, contacts, navigation, and file lookup.
- Maintaining local conversation rooms and selected user preferences.
- Displaying chat, voice, launcher, history, knowledge, and workspace interfaces.
- Maintaining a WebSocket connection for backend events and workspace updates.

The backend is responsible for the conversational service and other remote capabilities. The Android source contains a fixed Railway service address. The backend is not included in this repository, so its internal implementation, deployment configuration, model providers, and data-retention behaviour cannot be established from this Android source alone.

GIDEON is therefore not a fully self-contained offline AI model. Some device commands and speech recognition can run locally, but ordinary assistant conversations and several enhanced voice features require network access.

## Feature overview

The table describes what the source code indicates. It is not a claim that every feature has passed device testing.

| Area | What the Android source provides | Important qualification |
|---|---|---|
| Voice activation | Background service, Vosk wake-word listener, voice-session state management | Requires microphone permission, a usable Vosk model, and Android background-service support |
| Speech recognition | Streaming local Vosk transcription and cloud transcription fallback/race | Cloud transcription requires the backend; local recognition depends on the model being packaged |
| Spoken responses | Android TTS and a server-generated audio path | Server voice requires network access; Android TTS is the local fallback |
| Conversation | Typed chat, manual voice session, streamed assistant response | Main assistant response generation is backend-dependent |
| Offline commands | Local phrase handling for selected device actions | Only commands implemented in `OfflineCommandHandler` are local |
| Structured Android tools | SMS, calendar, email composition, clipboard, navigation, location, WhatsApp, contact creation, file search | Each action has different permission and Android-version requirements |
| Workspaces | Writing, research, teaching, planning, science, coding, and file interfaces | The Android side primarily renders backend-supplied workspace data and actions |
| Conversation history | Multiple chat rooms and locally stored messages | Stored in app-private JSON files |
| Memory | Local conversation context file and backend memory operations | Local history and backend memory are separate stores |
| Knowledge view | Knowledge graph visualisation screen | Temporarily unavailable pending a verified, authenticated backend API |
| Home launcher | Installable Android HOME activity with app list and launcher preferences | User must select Gideon as the default Home app |
| Floating assistant | Foreground overlay service and bubble | Requires the special “Display over other apps” access |
| Notification access | Notification listener service and notification parsing | Requires the user to grant Notification Access in Android settings |
| Accessibility | Service source class only | The service is not registered in the current manifest; screen reading and global actions are unavailable |
| Android assistant integration | VoiceInteractionService and VoiceInteractionSessionService classes | Default-assistant integration still needs device-level verification |

---

## Architecture

GIDEON is organised around a native Android application, several local controllers, and a remote backend.

```mermaid
flowchart TD
    U[User] --> UI[MainActivity and chat UI]
    U --> VOICE[WakeWordService]
    U --> HOME[HomeLauncherActivity]

    UI --> VM[GideonViewModel]
    VM --> CORE[GideonCore]
    VOICE --> CORE

    CORE --> OFFLINE[OfflineCommandHandler]
    CORE --> STREAM[StreamingLLMClient]
    CORE --> MEMORY[MemoryManager]
    CORE --> PERSONALITY[PersonalityManager]

    VOICE --> AUDIO[AudioCaptureEngine]
    AUDIO --> VOSK[VoskStreamingTranscriber]
    AUDIO --> STT[SttClient]
    STT --> VOSK
    STT --> BACKEND[Remote backend]

    STREAM --> BACKEND
    CORE --> CLIENT[GideonClient]
    CLIENT --> BACKEND

    VOICE --> SOCKET[GideonSocket]
    UI --> SOCKET
    SOCKET --> EVENTS[GideonEvent models]
    EVENTS --> WORKSPACE[GideonWorkspaceManager]
    WORKSPACE --> RENDER[Workspace renderers]

    OFFLINE --> ANDROID[Android system and installed apps]
    CLIENT --> TOOLS[CommandToolHandler]
    TOOLS --> ANDROID
```

The diagram is a conceptual view of the code paths. Some paths depend on missing classes identified later in this document.

### Main application entry

`SplashActivity` is the launcher activity declared first in the manifest. It displays the animated introduction and proceeds into the application flow.

`MainActivity` is the main assistant screen. Its implementation is split across several Kotlin extension files to keep different responsibilities separate:

- Activity lifecycle and event registration.
- Chat and room navigation.
- Voice controls and speech callbacks.
- UI construction, animation, and response rendering.
- Setup and observer registration.
- Adaptive display behaviour.
- Notifications and menus.

`GideonViewModel` exposes assistant state to the activity. It delegates message and speech operations to `GideonCore`.

### Core controller

`GideonCore` coordinates the local assistant path. It owns or connects several controllers, including:

- `VoiceController`
- `MemoryManager`
- `OfflineCommandHandler`
- `IntentDetector`
- `PersonalityManager`
- `ConversationController`
- `NotificationController`

It also creates the streaming response pipeline when required, manages response callbacks, and runs a periodic battery check. User requests are checked by the local offline command handler and then sent through `/stream` when not handled locally. Android does not currently provide a task planner or task lifecycle UI.

### Backend communication

The Android client uses more than one communication method:

| Component | Purpose | Backend route or connection |
|---|---|---|
| `GideonClient` | Standard requests, commands, TTS audio, health check | `/run`, `/tts`, `/health` |
| `StreamingLLMClient` | Incremental assistant responses using server-sent events | `/stream` |
| `SttClient` | Cloud transcription of captured PCM audio | `/transcribe` |
| `GideonSocket` | Live events, task updates, permissions, workspace events | WebSocket `/ws` |

The clients currently point to:

`a fixed Railway-hosted HTTPS endpoint`

The WebSocket client uses the secure `wss://` form of the same host.

The service address is embedded in source code. A future configuration improvement should move it into a controlled build configuration or environment-specific setting rather than requiring source edits.

---

## Voice pipeline

The voice system is one of the largest parts of the Android application.

### 1. Wake-word monitoring

`WakeWordService` is an Android foreground service. It owns the wake-word lifecycle and keeps a Vosk model available for wake phrase recognition.

The service:

- Starts as a foreground service with a notification.
- Acquires and renews a wake lock.
- Loads the Vosk model through `StorageService.unpack`.
- Listens for the configured wake phrase.
- Transitions between idle, listening, capturing, thinking, speaking, interrupted, and session-idle states.
- Ends an inactive session after a configured silence timeout.
- Returns to wake-word monitoring after a session ends.

The source loads the model from an application asset named `model`. The current repository tree does not contain an `app/src/main/assets/model/` directory. The model must be supplied and packaged before this part can work from a clean checkout.

### 2. Audio capture

`AudioCaptureEngine` captures microphone audio at 16 kHz. It includes voice-activity detection, RMS-level measurement, speech buffering, and hooks for acoustic echo cancellation and noise suppression where supported.

It also detects barge-in. This allows the user to speak while Gideon is speaking. The service can then interrupt playback and return to listening.

### 3. Local transcription

`VoskStreamingTranscriber` accepts audio frames from the capture engine and feeds them to Vosk. It does not open its own microphone. It works on audio supplied by `AudioCaptureEngine`.

The same loaded Vosk model is used for wake-word and in-session transcription, with different recognizer configurations.

### 4. Cloud transcription and fallback

`SttClient` sends the captured PCM audio to the backend `/transcribe` endpoint. The current source sets a 3-second cloud timeout.

The result selection is:

1. Use the cloud transcript if it arrives successfully within the timeout.
2. Otherwise use the transcript already produced locally by Vosk.

This gives the voice path a local fallback when the network is unavailable or slow. It does not make the remote conversational assistant itself fully offline.

### 5. Response speech

`SpeechManager` handles Android Text-to-Speech and audio playback. `GideonClient.requestTTS` requests server-generated speech when the Gideon Voice setting is enabled.

`TTSQueue` handles sentence-by-sentence speech for streamed responses. The Android voice can begin immediately, then hand off to the server-generated audio when it arrives. If the remote voice request fails, the local Android TTS path remains available.

### 6. Barge-in and session control

`VoiceState` defines the session states. `VoiceStateValidator` checks whether state transitions are valid.

When the user speaks during Gideon's response, the service can:

- Cancel the active streaming response.
- Flush queued speech.
- Reset the transcription state.
- Send a voice-interrupt event to the backend.
- Return to listening.

The voice path is coordinated mainly by `WakeWordService`, `AudioCaptureEngine`, `VoskStreamingTranscriber`, `SttClient`, `StreamingLLMClient`, `TTSQueue`, `SpeechManager`, and `VoiceController`.

---

## Message and backend pipeline

The Android application supports typed chat, manual microphone sessions, and wake-word sessions.

### Local command route

`GideonCore.sendMessage` checks local handling before the normal network response route. If `OfflineCommandHandler` recognises a supported command, it performs the local action and returns a local response.

This route is intended for low-risk commands such as opening an installed application. The source comments explicitly warn that this ordering should be reviewed if higher-risk actions are ever added to the offline handler.

### Streaming assistant route

Messages not handled locally are passed to `StreamingLLMClient`. It connects to the backend `/stream` endpoint and receives response data incrementally.

The application can display text as it arrives and pass sentences to `TTSQueue` for speech. The complete response is also delivered through a callback for conversation history and other UI consumers.

### Standard request route

`GideonClient` handles standard JSON requests through `/run`. It also supports:

- Backend health checks.
- User-name updates.
- Backend memory clearing.
- Server-generated speech requests.
- Structured action-trigger processing.
- Follow-up replies delivered back into the application through package-scoped broadcasts.

### Live event route

`GideonSocket` maintains a WebSocket connection. The connection is started from the background voice service so backend events can be received when the main activity is not visible.

`GideonEvent.kt` defines the event envelope and typed payloads. The event model includes task lifecycle, skill and tool activity, workspace updates, permission requests, voice events, and action execution.

When an event requires an on-screen response, the socket forwards it to the registered `MainActivity`. Workspace events are passed through `GideonWorkspaceManager` to the matching renderer.

---

## Commands and Android actions

GIDEON has two distinct command mechanisms. They should not be treated as interchangeable.

### Local phrase commands

`OfflineCommandHandler` recognises a defined set of phrases and performs the corresponding Android action without asking the backend to generate a normal response.

The current implementation covers categories such as:

- Opening supported installed applications.
- Opening Android settings pages.
- Searching the web or YouTube.
- Opening camera, gallery, contacts, clock, calculator, maps, and other supported apps or system screens.
- Turning the flashlight on or off.
- Adjusting media volume.
- Reading battery information.
- Reading the current time or date.
- Starting a call flow through the phone interface.

The exact command vocabulary is defined in `OfflineCommandHandler` and `FuzzyCommandNormalizer`. A phrase shown in the command reference screen should not be assumed to work unless it is routed to an implemented handler.

### Structured Android tools

`CommandToolHandler` receives structured tool names and JSON parameters from the backend action path.

The current dispatcher contains handlers for:

| Tool | Android-side behaviour |
|---|---|
| SMS | Uses Android SMS APIs and requires SMS permission |
| Calendar | Creates a calendar event and requires calendar access |
| Email | Opens a compatible email composition flow |
| Clipboard | Reads or writes clipboard content through Android clipboard APIs |
| Navigation | Opens a navigation or map intent |
| Location | Reads available device location and returns a result |
| WhatsApp | Opens a WhatsApp link with the supplied recipient and message prepared |
| Contact | Creates a contact and requires contacts write access |
| File search | Searches MediaStore for matching file names |

The Android app performs the local portion of each tool. The backend decides when to request a tool and supplies its parameters.

A few important limits:

- Opening WhatsApp with a prepared message is not the same as silently sending a WhatsApp message.
- Email composition opens a mail application. The Android code does not silently send email.
- File search is based on MediaStore. The source comments warn that generic documents may not be returned completely without a Storage Access Framework implementation.
- Location can only return information available through Android location providers and granted permissions.
- SMS and contact creation can change device data. These actions require careful permission and confirmation handling.

---

## Workspaces and structured content

The workspace screens are Android renderers for structured data. The code defines the presentation and action controls, while the backend supplies workspace content and updates.

The supported workspace identifiers include:

- Writing
- Research
- Teaching
- Planning
- Science
- Coding
- File

### Workspace data format

`GideonEvent.kt` defines typed event payloads. `GideonWorkspaceManager` tracks the active UI mode and workspace state.

`Block.kt` defines the structured content blocks that can be rendered. The current block types include:

- Text
- Source list
- List
- Schedule
- Variables
- Graph
- File list
- Progress
- Divider
- Action row
- Unknown block fallback

`BlockRenderer.kt` converts these blocks into Android views.

### Workspace actions

`WorkspaceAction.kt` maps action names received from the backend to labels and action metadata. It also marks destructive actions that require a confirmation step in the intended flow.

Workspace buttons send actions through `GideonSocket`. The Android UI does not itself implement the full writing, research, teaching, planning, science, coding, or file-processing engine. Those capabilities depend on the backend.

### Offline workspace behaviour

The workspace renderers contain offline states. When disconnected, they can keep showing the last workspace data available to the current UI, while pausing workspace actions. This should not be interpreted as a guarantee that all workspace content is permanently cached across process restarts.

---

## Memory and local data

The source contains several separate data stores. They serve different purposes.

### Conversation memory

`MemoryManager` stores user and assistant message pairs in the app-private file:

`gideon_memory.json`

The class trims the retained history to a maximum of 200 entries. This is local app storage, not a remote vector database.

### Chat rooms

`ChatRoomManager` stores room metadata in:

`gideon_rooms.json`

It stores each room's message history in a separate app-private file:

`room_<room-id>.json`

The active room identifier is stored in `gideon_rooms_prefs` SharedPreferences.

`ChatHistoryActivity`, `RoomAdapter`, and `MemoryUniverseView` display the rooms and their message history.

### User and application preferences

`PersonalityManager` stores the user's name, nickname, launch count, and onboarding-related values in SharedPreferences.

Other preferences are stored in named SharedPreferences files, including:

- `gideon_settings`
- `gideon_launcher_prefs`
- `gideon_rooms_prefs`

Settings include voice enablement, speech speed, wake-word enablement, voice style, theme, notification access state, and launcher layout/group preferences.

### Backend memory

`GideonClient.clearMemory` sends a `clear_memory` request to the backend. This is separate from clearing the local JSON conversation files.

Developers should preserve this distinction when changing memory controls. Clearing one store does not automatically prove that the other store has been cleared.

### Knowledge graph

`KnowledgeUniverseActivity` and `KnowledgeUniverseView` retain the graph screen and visualisation components, but the screen is currently disabled with an unavailable message and an empty graph. It makes no graph request. Re-enabling data access depends on a verified, authenticated backend API and its documented response contract.

---

## Android integrations and permissions

Optional Android permissions do not block basic app entry. Users can reach privacy review, onboarding, and Main without granting microphone, camera, contacts, SMS, calendar, location, media, or notification access. The app requests runtime access from the feature that needs it; denied features remain unavailable and can be retried. If Android stops showing a permission prompt after repeated denial, Gideon offers the app's Settings page. Overlay, write-settings, all-files, and battery-optimization access are not opened automatically during onboarding. Usage Access is not requested because no active usage-statistics consumer exists. Calls use the system dialer and do not require `CALL_PHONE`.

The manifest declares a broad set of Android capabilities. Some are normal runtime permissions. Others require the user to visit a dedicated Android settings screen.

| Capability | Why the application declares it |
|---|---|
| Internet and network state | Backend requests, streaming, WebSocket, cloud speech |
| Microphone and audio settings | Wake-word monitoring, voice capture, speech handling |
| Camera and flashlight | Camera launch and flashlight commands |
| Phone and contacts | Call flow and contact operations |
| SMS | SMS tool execution |
| Calendar | Calendar event creation |
| Fine and coarse location | Location and navigation features |
| External storage and media | File lookup |
| Manage all files | Broad file access declaration for document lookup use cases |
| Display over other apps | Floating assistant overlay |
| Foreground services | Persistent microphone and overlay service operation |
| Notifications and vibration | Service notification and user feedback |
| Wake lock and boot completed | Background voice service lifecycle |
| Alarm permissions | Alarm and timer-related integrations |
| Write settings and battery optimisation | Selected device settings and background operation |
| Bluetooth | Bluetooth-related device settings or access |
| Package usage and package queries | Installed-app queries; Usage Access has no active usage-statistics consumer |
| Accessibility service | Source class exists but is not registered in the current manifest |
| Notification listener binding | Notification access |
| Voice interaction binding | Android assistant integration |
| Device admin and lock device | Device lock integration |

Permission declarations do not mean that every feature is complete or that Android will grant access automatically.

### Special access

The user may need to enable these manually:

- Display over other apps.
- Notification access.
- All-files access.
- Modify system settings.
- Ignore battery optimisation.
- Device administrator access.
- Default digital assistant selection.
- Default Home app selection.

The exact steps vary by Android version and device manufacturer.

---

## Technology stack

### Build and language

| Component | Version or setting |
|---|---|
| Android Gradle Plugin | 8.0.0 |
| Gradle wrapper | 8.0 |
| Kotlin Android plugin | 1.8.21 |
| Kotlin serialization plugin | 1.8.21 |
| Java source and target compatibility | 11 |
| Kotlin JVM target | 11 |
| Compile SDK | 34 |
| Target SDK | 34 |
| Minimum SDK | 26 |
| Compose compiler extension | 1.4.7 |
| Compose BOM | 2023.04.01 |

**Build JDK:** Android Gradle Plugin 8.0 requires JDK 17 to run Gradle. The project compiles application bytecode for Java 11, but the Gradle runtime should use JDK 17.

### Main dependencies

| Library | Use in the project |
|---|---|
| AndroidX AppCompat | Activity compatibility and app UI |
| AndroidX ConstraintLayout | View layout |
| AndroidX DrawerLayout | Navigation drawer |
| AndroidX RecyclerView | Lists and room UI |
| Material Components | Material UI components |
| Jetpack Compose UI and Material 3 | Declared build dependencies; the inspected screens are predominantly Android Views, and active Compose usage has not been confirmed |
| Kotlin Coroutines | Asynchronous tasks |
| AndroidX WorkManager | Scheduled background work |
| OkHttp | WebSocket and HTTP networking |
| Vosk Android | Local speech recognition |
| Lottie | Animation |
| kotlinx.serialization | Structured event payload serialization |
| AndroidX SplashScreen | Splash-screen integration |

The exact dependency versions are declared in `app/build.gradle.kts`. Review compatibility before changing Kotlin, Compose, Android Gradle Plugin, WorkManager, Lifecycle, or Activity dependencies.

---

## Repository structure

The current tracked tree is organised as follows:

```text
GIDEON/
├── app/
│   ├── build.gradle.kts
│   └── src/
│       └── main/
│           ├── AndroidManifest.xml
│           └── java/
│               └── com/gideon/bridge/
│                   └── Kotlin application source files
├── gradle/
│   └── wrapper/
│       ├── gradle-wrapper.jar
│       └── gradle-wrapper.properties
├── .gitignore
├── build.gradle.kts
├── gradle.properties
├── gradlew
├── gradlew.bat
├── keystore.properties.template
├── settings.gradle.kts
└── README.md
```

The reviewed tree does not currently contain `app/src/main/res/`, `app/src/main/assets/`, `app/src/test/`, or `app/src/androidTest/`. These absences are significant because the application source references Android resources, view binding, XML service metadata, and a Vosk model asset.

---

## Source file guide

The following guide groups the 98 Kotlin files tracked in `app/src/main/java/com/gideon/bridge/`. The descriptions explain their apparent responsibility from their declarations and implementation. They do not imply that every class is currently reachable or buildable.

### Application lifecycle, screens, and navigation

| File | Responsibility |
|---|---|
| `GideonApp.kt` | Application initialisation, network monitoring setup, periodic worker scheduling, crash logging, and device integrity checks |
| `SplashActivity.kt` | Splash-screen activity and transition into the main app |
| `MainActivity.kt` | Main assistant activity, lifecycle, event registration, and high-level UI coordination |
| `MainActivityAdaptive.kt` | Time-of-day and battery-aware UI adjustments |
| `MainActivityChat.kt` | Chat drawer, room selection, message handling, and chat interactions |
| `MainActivityInvisible.kt` | Timed visibility behaviour for selected header elements |
| `MainActivityMoreMenu.kt` | Main screen's additional actions menu |
| `MainActivityNotify.kt` | In-app notifications and core warning effects |
| `MainActivityRouter.kt` | Capability routing hints and rotating input placeholders |
| `MainActivitySetup.kt` | Main screen observers, button wiring, speech callbacks, and message streaming setup |
| `MainActivityUI.kt` | Main screen layout, orb states, animations, theme application, and message rendering |
| `MainActivityVoice.kt` | Voice-related main activity extension points |
| `OnboardingActivity.kt` | First-run onboarding flow and user setup |
| `SettingsActivity.kt` | Assistant settings, voice, theme, wake word, notification, and related preferences |
| `PermissionActivity.kt` | Runtime permission explanation and permission requests |
| `PermissionCard.kt` | Main-screen permission request card and decision controls |
| `CommandsActivity.kt` | User-facing command reference |
| `AboutActivity.kt` | About screen |
| `VoiceOverlayActivity.kt` | Separate voice overlay activity; source comments indicate that this path is currently unreachable |
| `HomeLauncherActivity.kt` | Installable Home screen activity and installed-app launcher |
| `LauncherSettingsActivity.kt` | Launcher layout, group, and hidden-app settings |
| `LauncherPrefs.kt` | Persists launcher visibility, grouping, and layout preferences |

### Assistant orchestration and application state

| File | Responsibility |
|---|---|
| `GideonBrain.kt` | Thin adapter that forwards a command request to `GideonClient` |
| `GideonCore.kt` | Central local assistant coordinator |
| `GideonViewModel.kt` | Lifecycle-aware bridge between the activity and core |
| `ConversationController.kt` | Conversation processing and callback coordination |
| `GideonClient.kt` | Standard backend HTTP requests and structured action dispatch |
| `StreamingLLMClient.kt` | Server-sent-event streaming client |
| `GideonSocket.kt` | Backend WebSocket connection and event routing |
| `GideonEvent.kt` | Typed event envelope and payload models |
| `GideonStateController.kt` | Main screen state and warning/offline state presentation |
| `GideonWorkspaceManager.kt` | Workspace state and UI-mode management |
| `IntentDetector.kt` | Lightweight intent classification |
| `PredictiveProcessor.kt` | Partial transcript processing and prediction support |
| `PersonalityManager.kt` | User identity preferences and prompt/welcome-message enrichment |
| `NetworkManager.kt` | Connectivity monitoring and queued message retry support |
| `UIController.kt` | Theme colours and UI transition helpers |
| `GideonTheme.kt` | Shared visual palette, spacing, radius, type, and elevation helpers |
| `ThemeManager.kt` | Persistent dark/light theme preference |

### Voice, speech, and audio

| File | Responsibility |
|---|---|
| `WakeWordService.kt` | Foreground wake-word service and voice-session lifecycle |
| `AudioCaptureEngine.kt` | Continuous microphone capture, voice activity detection, audio buffering, and barge-in |
| `VoskStreamingTranscriber.kt` | Local streaming speech-to-text |
| `SttClient.kt` | Cloud transcription request with local Vosk fallback |
| `SpeechManager.kt` | Android TTS, server audio playback, and speech callbacks |
| `TTSQueue.kt` | Sentence queue and speech handoff for streamed replies |
| `VoiceController.kt` | Voice state and speech command wrapper |
| `VoiceState.kt` | Voice state definitions and transition validation |
| `VoiceInputFilter.kt` | Filtering of filler words, ambiguous input, and session-stop phrases |
| `VoiceOverlayBridge.kt` | Weak-reference bridge to the voice overlay activity |
| `GideonVoiceInteractionService.kt` | Android VoiceInteractionService entry point |
| `GideonAssistService.kt` | Android VoiceInteractionSessionService |
| `GideonVoiceSession.kt` | Voice interaction session implementation |

### Android actions, device services, and command handling

| File | Responsibility |
|---|---|
| `OfflineCommandHandler.kt` | Local phrase-based Android command handling |
| `CommandToolHandler.kt` | Structured backend tool dispatch to Android APIs |
| `FuzzyCommandNormalizer.kt` | Normalisation of command wording |
| `GideonOverlayService.kt` | Floating assistant bubble and foreground overlay |
| `GideonAccessibilityService.kt` | Unregistered accessibility service shell; event handling is disabled |
| `GideonNotificationService.kt` | Notification listener service |
| `NotificationController.kt` | Notification access checks, settings navigation, and notification parsing |
| `ScreenStateReceiver.kt` | Runtime screen-on and screen-off event handling |

### Conversation history, memory, and knowledge views

| File | Responsibility |
|---|---|
| `MemoryManager.kt` | Local assistant conversation context in `gideon_memory.json` |
| `ChatRoom.kt` | Chat room data model |
| `ChatRoomManager.kt` | Local room metadata and per-room message persistence |
| `RoomAdapter.kt` | Room list adapter and room actions |
| `ChatHistoryActivity.kt` | Conversation history and room detail screen |
| `MemoryUniverseView.kt` | Animated visualisation of chat rooms |
| `KnowledgeUniverseActivity.kt` | Disabled knowledge graph screen and node detail panel; no backend request is made |
| `KnowledgeUniverseView.kt` | Interactive knowledge graph visualisation, currently shown with no graph data |

### Workspaces and structured rendering

| File | Responsibility |
|---|---|
| `Block.kt` | Structured workspace content model and JSON parsing |
| `BlockRenderer.kt` | Converts structured content blocks into Android views |
| `WorkspaceAction.kt` | Workspace action registry and action metadata |
| `WritingWorkspace.kt` | Writing workspace renderer |
| `ResearchWorkspace.kt` | Research workspace renderer |
| `TeachingWorkspace.kt` | Teaching workspace renderer |
| `PlanningWorkspace.kt` | Planning workspace renderer |
| `ScienceWorkspace.kt` | Science workspace renderer |
| `CodingWorkspace.kt` | Coding workspace renderer |
| `FileWorkspace.kt` | File workspace renderer |
| `DebugWorkspaceTrigger.kt` | Debug-only sample workspace and permission event trigger |

### Visual effects and animation components

| File | Responsibility |
|---|---|
| `GideonCoreView.kt` | Main animated assistant core and visual state display |
| `GideonLivingBackground.kt` | Procedural animated background |
| `GideonSplashView.kt` | Animated splash visual |
| `EnergyCore.kt` | Core glow and iris drawing |
| `EyelidPanel.kt` | Core eyelid/panel drawing |
| `HolographicRing.kt` | Ring animation |
| `ElectricArcRenderer.kt` | Electric arc effects |
| `CircuitTrace.kt` | Circuit-line animation |
| `DataReadout.kt` | Floating data particle/readout effects |
| `MechanicalFragment.kt` | Animated mechanical fragment movement |
| `NeuralLink.kt` | Animated neural connection |
| `NeuralNetworkField.kt` | Neural network field drawing and animation |
| `NeuralParticle.kt` | Neural particle movement |
| `Particle.kt` | Individual particle model |
| `ParticleSystem.kt` | Particle pooling, spawning, and drawing |
| `SyntaxHighlighter.kt` | Code syntax highlighting support |

---

## Build and development setup

### Requirements

Once the missing project files and source mismatches have been restored, the intended build environment is:

- Android Studio with Android SDK Platform 34.
- JDK 17 for the Gradle runtime.
- Android SDK Build Tools compatible with SDK 34.
- Android device or emulator running Android 8.0 (API 26) or later.
- Network access to download Gradle and Maven dependencies.
- The required Vosk model under the expected application asset location.
- The missing Android resources and classes listed in [Known repository gaps](#known-repository-gaps-and-build-readiness).

The project includes the Gradle wrapper. Use the wrapper rather than relying on a globally installed Gradle version.

### Clone the repository

```bash
git clone https://github.com/Alexsco-Official/GIDEON.git
cd GIDEON
```

### Open in Android Studio

Open the repository root as an Android Studio project. Set the Gradle JDK to JDK 17.

Gradle sync and compilation are expected to expose the source/resource gaps described below until those gaps have been corrected. The commands here describe the intended build process, not a claim that the current checkout passes.

### Build a debug APK

Linux or macOS:

```bash
chmod +x gradlew
./gradlew assembleDebug
```

Windows:

```bat
gradlew.bat assembleDebug
```

Expected APK output after a successful build:

```text
app/build/outputs/apk/debug/app-debug.apk
```

### Install on a connected device

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

USB debugging and Android Platform Tools must be enabled and installed.

### Useful Gradle commands

```bash
./gradlew --version
./gradlew tasks
./gradlew clean
./gradlew assembleDebug --stacktrace
./gradlew assembleRelease --stacktrace
```

On Windows, use `gradlew.bat` in place of `./gradlew`.

---

## Release signing

The app's release signing configuration reads credentials from a local `keystore.properties` file in the repository root.

The repository contains `keystore.properties.template` as a format example.

1. Copy `keystore.properties.template` to `keystore.properties`.
2. Set the correct keystore path.
3. Set the keystore password.
4. Set the key alias.
5. Set the key password.
6. Keep the real properties file and keystore out of Git.
7. Run the release build after the repository's build gaps have been resolved.

```bash
./gradlew assembleRelease
```

The release build configuration throws a Gradle exception when required signing properties are missing.

**Never commit a real keystore or signing password.** The repository's Gradle comments and signing template warn that signing credentials may have existed in earlier repository history. If a real signing key or password was exposed, assess that exposure separately. Adding the file to `.gitignore` prevents future accidental commits but does not erase earlier Git history.

---

## Privacy and security notes

GIDEON can access sensitive parts of an Android device. These permissions should be explained to users and requested only when the related feature is needed.

### Sensitive access

- **Microphone:** voice capture and wake-word listening.
- **Location:** device location lookup.
- **Contacts:** reading and creating contacts.
- **SMS:** sending text messages through the SMS tool.
- **Calendar:** reading and creating calendar events.
- **All-files access:** broad storage visibility. This is substantially more sensitive than access to selected media.
- **Overlay:** drawing the floating assistant above other applications.
- **Notification access:** reading notifications from other apps.
- **Accessibility:** the service is not registered in the current manifest, so it does not currently read screen content or perform global actions.
- **Device administrator:** can grant device-management capabilities when correctly implemented and enabled.
- **Package visibility:** querying installed applications.

### Network transport

The manifest currently sets:

```xml
android:usesCleartextTraffic="true"
```

The inspected backend clients use HTTPS and WSS URLs. Review whether cleartext traffic is still required. If it is not required, remove the broad cleartext allowance and enforce secure transport.

### Backup behaviour

The manifest currently sets `android:allowBackup="true"`. Review whether local conversation files, preferences, and other private assistant data should be included in Android backup.

### Backend data

The Android source sends user messages, a device identifier, and user-name fields to the backend. It also sends microphone audio to the cloud transcription endpoint when that route is available.

The backend source is not part of this repository. Do not make privacy claims about backend retention, encryption at rest, model-provider processing, or deletion behaviour without reviewing the backend implementation and its hosting configuration.

### Google Play and Android policy

Before public distribution, review the policy requirements for:

- `MANAGE_EXTERNAL_STORAGE`
- `QUERY_ALL_PACKAGES`
- Accessibility services
- SMS and call permissions
- Notification listener access
- Foreground microphone services
- Device administrator use

A permission being technically available does not mean its use is automatically acceptable under Google Play policy.

---

## Known repository gaps and build readiness

This section is deliberately explicit. These findings were identified from the tracked `main` branch tree and source references. They should be resolved before describing the repository as build-ready.

### 1. Android resources are absent

The tracked tree contains `AndroidManifest.xml` and Kotlin files, but no `app/src/main/res/` directory.

The source references resources such as:

- `R.layout.activity_main`
- `R.layout.activity_settings`
- `R.drawable.gideon_icon`
- `R.string.app_name`
- `R.style.AppTheme`
- `R.xml/interaction_service`
- `R.xml/device_admin`

`MainActivity` also imports the generated `ActivityMainBinding` class. That binding requires the corresponding layout XML.

Without the resource files, Android resource generation and compilation cannot be expected to succeed.

### 2. Application assets are absent

`WakeWordService` loads a Vosk model from the application asset name `model`. The reviewed repository tree contains no `app/src/main/assets/` directory or model files.

The model must be supplied in the correct format and location. The model's licence and redistribution terms should also be checked before committing it.

### 3. Referenced Kotlin classes are missing

The following names are referenced by the tracked code or manifest but do not have matching source files in the reviewed tree:

| Missing class | Where it is referenced |
|---|---|

These are not documented as implemented features until their source is restored or their references are deliberately removed.

The separately reviewed backend supports multi-step planning through `/run` for typed chat, but its `process_multi_step()` path does not cover `/stream`. GideonCore sends ordinary typed and voice requests through `/stream`; this Android project therefore does not currently expose that backend planning path or implement task progress, completion, failure, cancellation, or recovery handling. Do not treat multi-step planning as available through the Android chat flow.

### Strict Mode and app-usage features are unavailable

Strict Mode levels, app monitoring and blocking, per-app session limits, and screen-time reports are not implemented. Usage Access is optional; the app currently has no active consumer of Android usage statistics. These features remain unavailable pending a separate design and implementation.

### 4. Knowledge graph integration is disabled

The graph screen code remains in the project as an unconnected visual layout; no in-app route currently reaches it. It does not fetch or display graph data. Do not add a client request based only on a device identifier. Re-enabling this integration requires a verified, authenticated backend API, a documented response contract, and appropriate device-level data isolation.

### 6. Accessibility service is disabled

`GideonAccessibilityService` remains as an unregistered source class. Its event callback is empty, and the current manifest does not register it. It does not provide screen reading or global device control. The prior callback searched for nodes labelled "Allow" and clicked them; that automatic action has been removed. Gideon does not approve system permission prompts.

### 7. Voice overlay reachability needs review

`VoiceOverlayActivity` and `VoiceOverlayBridge` exist, but source comments describe the activity as currently unreachable. The main floating assistant implementation is `GideonOverlayService`.

The intended relationship between the floating bubble, the separate voice overlay activity, and the current voice service should be clarified.

### 8. Build configuration needs a compatibility pass

The project currently pins:

- Android Gradle Plugin 8.0.0
- Gradle 8.0
- Kotlin 1.8.21
- Compose compiler extension 1.4.7
- Several newer AndroidX and Kotlin serialization dependency versions

The versions should be checked as a set. In particular, review Lifecycle, Activity, WorkManager, and kotlinx.serialization versions against the pinned Kotlin and Android Gradle Plugin versions. Do not upgrade one item in isolation.

The app also references `proguard-rules.pro`, but that file is not present in the tracked tree. Minification is currently disabled, but the missing file should still be reconciled with the release configuration.

### 9. No test source tree is present

The reviewed repository tree does not contain `app/src/test/` or `app/src/androidTest/`. No automated unit or instrumentation test suite is included in this snapshot.

Manual device testing is therefore especially important after the missing files are restored.

### 10. The repository has not been build-verified

This documentation review inspected the tracked source tree and configuration. It did not establish a successful clean Gradle build or a successful installation on a device.

The right next step is to restore the missing resources, assets, and classes, resolve dependency mismatches, then run a clean debug build and test each major feature on a real device.

---

## Testing

No automated test directories were present in the reviewed tree.

Once the build gaps are fixed, a useful manual test pass should cover:

1. Fresh installation and first-run onboarding.
2. Runtime and special permission flows.
3. Typed chat with a working network.
4. Typed chat without a network.
5. Local offline commands.
6. Wake-word detection with the Vosk model installed.
7. Local transcription when offline.
8. Cloud transcription and timeout fallback.
9. Streaming responses and sentence-by-sentence speech.
10. Barge-in while Gideon is speaking.
11. SMS, calendar, contacts, email composition, WhatsApp, navigation, location, and file search.
12. Workspace open, update, action, offline, and permission events.
13. Conversation room creation, rename, deletion, and history restoration.
14. Memory clearing in both local and backend stores.
15. Overlay operation after app backgrounding and device restart.
16. Notification listener behaviour.
17. Home launcher selection and app launching.
18. Battery optimisation and background restrictions on different Android manufacturers.
19. Release signing and installation of the signed APK.

Do not test destructive or privacy-sensitive actions against real personal data until the permission and confirmation flows have been reviewed.

---

## Development guidance

- Preserve the existing application ID unless a deliberate migration is planned.
- Treat the manifest as security-sensitive configuration.
- Keep signing credentials and private model assets out of source control unless their distribution terms and storage are appropriate.
- Keep the local JSON memory, chat-room history, SharedPreferences, and backend memory operations distinct.
- Preserve the local Vosk fallback when changing cloud transcription.
- Preserve cancellation and queue-flush behaviour when changing voice streaming.
- Keep the WebSocket event names and payloads aligned with the backend event schema.
- Treat workspace action names as a shared contract between Android and backend code.
- Do not claim a backend feature works based only on an Android renderer.
- Test foreground services, microphone behaviour, overlays, and background restart behaviour on physical devices.
- Record which Android versions and device manufacturers have been tested.

## Author and licence

**Author:** Adegolu Alexander Oluwatobi (Alexsco)  
**GitHub:** [@Alexsco-Official](https://github.com/Alexsco-Official)

No licence file was present in the reviewed repository tree. Unless a licence is added, the project remains subject to default copyright rules. Do not assume that others have permission to use, modify, or redistribute the code.
