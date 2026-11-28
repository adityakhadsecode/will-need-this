# Project Blueprint: Will Need This

> **Tagline:** The AI-Native, Local-First "Second Brain" and Context-Aware Saver for Android.  
> **Package / App ID:** `com.willneedthis.app`  
> **Target OS:** Android 14+ (API 34) & Backward Compatible to Android 8.0 (API 26)  
> **Primary Language:** Kotlin  
> **UI Toolkit:** Jetpack Compose (Material 3)  
> **Architectural Pattern:** Clean Architecture + MVI (Model-View-Intent) + Local-First Engine

---

## 1. Executive Summary & Problem Statement

### 1.1 The Core Problem
Modern smartphone users consume content constantly across Instagram (Reels, profiles), YouTube (videos, channels), browsers (articles, documentation, tools), messaging apps (files, audio clips), and camera rolls (screenshots, quick snapshots).

Users frequently hit "Save" or "Share" to bookmark these gems for the future, but encounter the **"Graveyard of Saved Items"** phenomenon:
1. **Loss of Context:** In standard bookmarkers, you only save the raw URL or file. You forget *why* you saved it, what idea it sparked, or what action you intended to take.
2. **Search Paralysis:** You remember having saved an inspiring reel about video editing tricks two months ago, but searching for "video editing" in Instagram saves or Chrome bookmarks yields zero relevant results.
3. **Friction at Ingestion:** If saving an item requires opening a heavy app, manually choosing 5 tags, typing a paragraph, and picking a folder, users abandon it and rely on screenshots or native saves that get lost.
4. **Scattered Formats:** Files, audio, links, reels, channels, screenshots are fragmented across different apps.

### 1.2 The Solution: "Will Need This"
**Will Need This** solves this with an AI-native ingestion and retrieval pipeline:
- **Zero-Friction Ingestion:** Android native Share Target overlay pops up immediately over any app (Instagram, YouTube, browser, Files) without interrupting user flow.
- **"Record and Save" (Voice Intent Capture):** Capture your train of thought in 3 seconds using on-device voice recording. Say: *"Save this under Video Projects, I want to copy this camera transition for next month's launch."*
- **Offline, Private Transcription:** Powered by an on-device `whisper.cpp` engine. Zero cloud cost, instantaneous, and strictly private.
- **BYOK (Bring Your Own Key) Multi-LLM Intelligence:** Users supply their own API key (OpenAI, Gemini, Anthropic, Groq, or local Ollama). The LLM digests the user note, media metadata, and context to automatically categorize into folders, generate action tags, and summarize.
- **Semantic Vector & Hybrid Retrieval:** Ask your app naturally: *"What was that reel I saved about motion transitions for launch video?"* The app matches vectors across transcribed voice notes, extracted titles, notes, and OCR text, returning exact files and links in milliseconds.
- **Google Drive Cloud Sync:** Automatic background backup and synchronization so nothing is ever lost across device upgrades.

---

## 2. Core Features & User Workflows

```
┌─────────────────────────────────────────────────────────────────────────────┐
│                            USER WORKFLOW OVERVIEW                           │
└─────────────────────────────────────────────────────────────────────────────┘

  [ Instagram / YouTube / Web / Files ]
                  │
          Tap "Share via..."
                  │
                  ▼
  ┌───────────────────────────────┐
  │  "Will Need This" Share Sheet │ ◄── Transparent, non-blocking overlay
  └───────────────┬───────────────┘
                  │
        ┌─────────┴─────────┐
        ▼                   ▼
  [ Type Quick Note ]  [ "Record Yourself" ] ──► Local Whisper.cpp (Offline STT)
        │                   │                         │
        └─────────┬─────────┘                         ▼
                  │                            Instant Transcript
                  ▼                                   │
      ┌───────────────────────┐                       │
      │ Metadata Extractor    │                       │
      │ (OG Tags, Scraper,    │                       │
      │  OCR if Screenshot)   │                       │
      └───────────┬───────────┘                       │
                  │                                   │
                  ▼                                   ▼
        ┌───────────────────────────────────────────────────┐
        │       BYOK AI Engine (Gemini / OpenAI / Groq)     │
        │ - Intent analysis & auto-categorization           │
        │ - Folder recommendation / assignment              │
        │ - Tag extraction & Actionable summary generation  │
        └─────────────────────────┬─────────────────────────┘
                                  │
                                  ▼
        ┌───────────────────────────────────────────────────┐
        │            Local-First Storage Engine             │
        │ - Room DB / SQLite (Metadata, Items, Transcripts) │
        │ - ObjectBox / sqlite-vec (Embeddings Index)       │
        │ - Local App Storage (Audio blobs, media cache)    │
        └─────────────────────────┬─────────────────────────┘
                                  │
                                  ▼
        ┌───────────────────────────────────────────────────┐
        │             Cloud Backup & Sync Engine            │
        │ - Google Drive AppData / Storage Sync             │
        │ - Differential synchronization                    │
        └───────────────────────────────────────────────────┘
```

### 2.1 The Ingestion Engine (Share Target)
- **Universal Payload Interception:**
  - **Links:** Instagram Reels (`/reel/...`), Instagram Profiles/Channels (`/username`), YouTube Videos & Shorts, YouTube Channels (`/@handle`), Twitter/X posts, generic web URLs.
  - **Images & Screenshots:** PNG, JPEG, WebP.
  - **Audio Files:** Voice memos, music clips, downloaded MP3/WAV/M4A.
  - **Documents:** PDFs, text snippets, markdown files.
- **Asynchronous Metadata Enrichment:**
  - Fetches OpenGraph preview (image, title, channel name, description) in the background so the share overlay remains instantaneous (< 150ms to render).

### 2.2 The "Record and Save" Voice Ingestion Flow
1. User taps "Share" on Instagram Reel -> selects **Will Need This**.
2. A sleek bottom sheet appears with the Reel title and thumbnail preview.
3. User taps the microphone button (`Hold to Record` or `Tap to Start/Stop`).
4. User speaks naturally:  
   *"Add this to Creator Ideas, note that I will recreate this style of lighting for my desk tour video next month."*
5. Local `whisper.cpp` transcribes the voice memo in ~1.2 seconds offline.
6. The voice audio `.m4a` and text transcript are stored together.
7. AI analyzes the transcript:
   - Identifies target folder: `Creator Ideas`
   - Identifies user intention: `Recreate desk tour lighting style`
   - Adds auto-tags: `#Lighting`, `#DeskTour`, `#Recreation`
8. User can dismiss immediately; processing completes in background WorkManager.

### 2.3 Semantic Vector Retrieval ("Ask My Brain")
Users rarely remember exact file names or URL slugs. Instead, they remember **concepts, feelings, and intentions**:
- **Query:** *"Show me the reel where I said I wanted to test the lighting setup for desk tour"*
- **Search Mechanics:**
  1. User enters natural language prompt (voice or text).
  2. Prompt is converted to an embedding vector via BYOK Embedding model (e.g. OpenAI `text-embedding-3-small`, Gemini Embeddings, or local on-device mini-embedding model).
  3. Vector engine executes Cosine Similarity against all indexed items (Item text + Voice note transcript + OCR text).
  4. Hybrid ranker combines Vector Similarity score + Full-Text Search (FTS5) score + Recency weights.
  5. Top matches are presented with highlight snippets explaining *why* they matched.

### 2.4 Bring Your Own Key (BYOK) AI Architecture
- **Supported Providers:**
  - **Google Gemini:** Gemini 1.5 Flash, Gemini 1.5 Pro, Gemini 2.0 Flash (fastest, high free tier limits).
  - **OpenAI:** GPT-4o-mini, GPT-4o.
  - **Anthropic Claude:** Claude 3.5 Haiku, Claude 3.5 Sonnet.
  - **Groq:** Llama 3.3 70B, Mixtral (sub-second ultra-low latency).
  - **Ollama (local):** models served from your own computer on the same network.
  - **Custom endpoint:** any API that speaks the OpenAI or Anthropic format (OpenRouter, DeepSeek, Together, LM Studio, vLLM, LiteLLM and others). You enter a base URL (a full request URL pasted from the provider's docs is trimmed to its root), the API style, an optional name and the key.
- **Live model lists:** once a key is entered the app checks it and fetches the provider's models, then picks a sensible default. The model picker lists everything the provider offers, with search for long lists, and accepts a typed model id.
- **Security:** API keys stored securely in **Android KeyStore** via `EncryptedSharedPreferences`. Never transmitted to third-party intermediate servers.

### 2.5 Local Whisper.cpp Speech-to-Text Engine
- **Why Whisper.cpp?**
  - 100% offline functionality: Voice notes transcribe on planes, subways, or when cellular data is disabled.
  - Zero API cost: No per-minute audio billing.
  - Privacy guarantee: Personal voice recordings never leave the device.
- **Model Distribution:**
  - Base recommendation: `ggml-tiny.bin` (~75 MB) or `ggml-base.bin` (~140 MB).
  - Downloadable on first launch or bundled in asset packs.
  - Highly optimized for ARM NEON and Android Vulkan/NPU acceleration.
- **Reel audio:** when an Instagram Reel is shared, the capture sheet offers "Transcribe what's said in the reel". The video is fetched in the background, its audio is decoded and resampled to 16 kHz on the phone, and whisper.cpp transcribes it. The transcript is stored with the reel: it's searchable, the AI reads it when filing, and "Save as a note" keeps it as a note of its own. Private or removed reels can be transcribed from a downloaded copy ("Choose the video").
- **Keep voice recordings (setting):** on by default. Turned off, a voice note's audio is deleted once it has been transcribed and only the text is kept, including for notes recorded earlier.

### 2.6 Google Drive Cloud Backup & Synchronization
- Seamless backup of:
  - SQLite database snapshot (items, categories, transcripts, embeddings).
  - Audio voice notes directory (`/recordings/`).
  - Cached media thumbnails.
- Supports scheduled background sync (Wi-Fi only + Charging option).
- Restorable to any new Android phone with Google Sign-In.
- Needs a one-time Google Cloud registration (Drive API, consent screen, Android OAuth client). See [SETUP.md](SETUP.md). Failures are kept and shown in Settings with the reason and a fix action. Network errors and rate limits are retried, and an expired token is refreshed once automatically.

---

## 3. User Interface & Screen Architecture

### 3.1 UI Design Methodology (Appllama Skills)
All UI/UX design and screen implementation for **Will Need This** follows the installed **Appllama skills** ([`.agents/skills/appllama-usage`](../.agents/skills/appllama-usage/SKILL.md) and [`.agents/skills/appllama-app-design-skill`](../.agents/skills/appllama-app-design-skill/SKILL.md)), adapted to our **Native Android (Kotlin + Jetpack Compose + Material 3)** stack:

1. **Study Before Drawing (`appllama-usage`):** Reference top-grossing capture, bookmarking, voice-note, and second-brain apps via the **Appllama MCP** (`https://mcp.appllama.io/mcp`) to extract proven layout skeletons, hierarchy, and navigation patterns before implementing each screen.
2. **Native Fidelity Laws:**
   - **Both Themes Day One:** Every screen uses semantic Material 3 / custom tonal color tokens verified in both **Dark** and **Light** modes.
   - **Native Controls & Iconography:** System Share Sheet, Material switches, native detented ModalBottomSheet, and unified **Material Symbols Rounded** iconography (zero emoji in UI chrome).
   - **Typography & Tabular Numerals:** Clear type ramp (Display, Headline, Title, Body, Label) with `tabular-nums` for counts, voice durations (`0:09`), and file sizes.
3. **Anti-Slop Discipline:**
   - **Locked Single Accent:** Signal Coral / Vermilion (`#DC4A2D` Light / `#F06449` Dark) — reserved exclusively for primary actions, active states, and the "Record Yourself" capture trigger. No generic purple/indigo AI gradients.
   - **Locked Warm Grey Neutrals:** Cohesive warm archival stone/charcoal neutrals (`#FAF8F5` / `#121110` backgrounds, `#FFFFFF` / `#1C1A18` cards).
   - **Shape Lock:** Strict corner-radius scale — `16dp` cards, `12dp` inner thumbnails/inputs, full pill (`9999dp`) buttons and filter chips.
   - **Complete State Cycles:** Every screen ships empty, loading (shape-matched skeletons), offline, error, and populated states.
4. **Navigation Semantics:**
   - **4 Peer Bottom Tabs:** `Vault`, `Ask AI`, `Folders`, `Settings` (each keeping its own stack; full-screen detail and player screens push onto the root stack above tabs).
   - **System Share Target Overlay:** Translucent overlay + detented `ModalBottomSheet` over external apps so users capture and return in under 3 seconds.
5. **Pre-Build Mockup Review Gate:** Before writing application code, high-fidelity UI mockups for all core screens are generated, reviewed by the user, and saved into `docs/` upon approval (`"done"`).
6. **Emulator Verification Loop:** During implementation, every flow is verified end-to-end on an Android Emulator (60 fps motion, dark/light mode, edge-to-edge safe areas, keyboard avoidance, and hardware back behavior).

```
┌─────────────────────────────────────────────────────────────────────────────┐
│                           CORE SCREEN NAVIGATION                            │
└─────────────────────────────────────────────────────────────────────────────┘

                                ┌───────────────┐
                     ┌─────────►│  Main Screen  │◄─────────┐
                     │          └───────┬───────┘          │
                     │                  │                  │
           Bottom Navigation            │                  │
        ┌────────────┼────────────┐     │                  │
        ▼            ▼            ▼     ▼                  │
    ┌────────┐  ┌─────────┐  ┌────────┐ ┌────────────────┐ │
    │ Library│  │ Search  │  │Folders │ │ "Ask My Brain" │ │
    │  Feed  │  │ & Query │  │ & Tags │ │   AI Chat UI   │ │
    └────────┘  └─────────┘  └────────┘ └────────────────┘ │
                                                           │
                                                           │
    [ System Share Intent ] ───► [ Floating Quick Capture ]┘
                                       Overlay
```

### 3.2 Screen Breakdown

#### Screen 1: Quick-Capture Overlay (Share Sheet Activity)
- **Visuals:** Clean elevated tonal `ModalBottomSheet` over a dimmed scrim of whatever app the user is sharing from (Instagram, YouTube, Browser).
- **Header:** Source indicator pill (`Instagram Reel`, `YouTube Channel`, `Web Link`, `Image`) + drag handle.
- **Preview Card:** Compact thumbnail (`12dp` radius), extracted title, author handle.
- **Action Zone:**
  - Large tactile Signal Coral Microphone button (`Record & Save`) with live audio waveform & offline `whisper.cpp` streaming transcript preview.
  - Text input: *"Add quick notes or tap mic to speak..."*
  - Folder pill selector: Defaults to `Auto-Detect (AI)` or tap to pick manually.
- **Bottom Actions:** `Cancel` | `Save` (enqueues background processing and immediately returns user to source app).

#### Screen 2: Vault — Home Library Feed
- **Top Bar:** App title (`Will Need This`), subtle Google Drive Sync status pill (`Synced`), and layout toggle.
- **Hero Search Bar:** Pill search bar (*"Search notes, reels, transcripts..."*) with instant voice search trigger.
- **Hashtag Row:** your own hashtags first, then the most used ones (`#recipes · 12`). Tap one to filter the feed, tap it again to clear. "Edit" adds or removes hashtags, and long-pressing one opens its page or removes it from the row.
- **Feed Layout:** Clean, scannable vertical feed / optional 2-column grid:
  - **Item Card Elements:**
    - High-quality thumbnail (`12dp` radius) with source/duration badge (`Reel 0:34`, `OCR`).
    - Title / Author Handle.
    - **"Your Intent" Callout Box:** Spoken note transcript highlighted cleanly inside the card (*"Recreate this desk lighting setup for next month's tour"*).
    - Folder pill with Material folder icon (e.g., `Video Ideas`), voice playback duration chip (`0:09`), and tags.

#### Screen 3: "Ask My Brain" Conversational Search Interface
- **Layout:** Dedicated chat-first screen for natural language exploration.
- **Suggested Quick Prompts:**
  - *"Show reels I saved this week about coding"*
  - *"Find audio notes where I brainstormed project names"*
  - *"What was that channel recommended for UI design?"*
- **Response Format:**
  - AI provides a concise synthesized response:  
    *"You saved 2 reels related to desk lighting. Here is the one where you mentioned recreating the style for your desk tour video:"*
  - Embedded interactive cards directly in the chat bubble for instant playback or opening.
- **Previous Chats:** every conversation is saved on the phone. The history button lists them (newest first, with question counts) so you can reopen, delete or clear them. "New" starts a fresh conversation.

#### Screen 4: Item Detail & Deep Dive Screen
- **Full Media Viewer:** Integrated ExoPlayer for saved videos/audios, image zoom viewer for screenshots.
- **Direct External Actions:** `Open in Instagram`, `Open in YouTube`, `Copy Link`, `Share`.
- **Audio Voice Note Player:** Waveform scrub bar with synchronized word-by-word transcript highlighting.
- **AI Context Card:**
  - Key Insights / Summary.
  - Action items extracted from your note.
  - Folder & Tag re-assignment dropdown.
  - Re-generate AI summary button.
- **Said in the Reel (Instagram Reels):** transcribe the reel's audio on demand, then copy the transcript or "Save as a note". If Instagram won't serve the video, you can choose a downloaded copy instead.

#### Screen 5: Folders & Knowledge Clusters
- **Folder Views:** Grid of custom and AI-generated folders.
- **Folder Card:** Folder icon, Title, item count, and mini preview thumbnails.
- **Smart Clusters:** AI-grouped topics based on semantic clustering (e.g., *"Photography Tips"*, *"Side Hustles"*, *"Workout Routines"*).

#### Screen 6: Settings & BYOK Hub
- **AI Provider Selector:** dropdown menu (Google Gemini, OpenAI, Anthropic, Groq, Ollama, Custom endpoint), with each provider's status (in use, connected, not set up).
- **API Key Management:** Secure key input field with visibility toggle and "Test Connection" button.
- **Model Selectors:** Dropdown for Reasoning LLM and Embedding Model.
- **Whisper.cpp Manager:**
  - Model status: `Tiny (Installed - 75 MB)` | `Base (Available - 142 MB)`.
  - Download / Delete buttons.
  - Toggle: "Keep voice recordings". When off, audio is deleted once transcribed.
- **Cloud Sync:**
  - Google Drive Connect button.
  - Last synced timestamp, "Backup Now", "Restore from Drive".
  - Toggle: "Sync only over Wi-Fi".

---

## 4. Value-Add Capabilities (What We Can Add)

Beyond the baseline requirements, the following features elevate "Will Need This" from a basic bookmark manager to an essential productivity powerhouse:

| Enhancement | Value Proposition | Implementation Mechanism |
| :--- | :--- | :--- |
| **On-Device OCR for Screenshots** | Automatically reads text inside saved screenshots, slide decks, receipts, or memes so they become 100% searchable. | Google ML Kit Text Recognition (On-Device, 0 ms latency, free). |
| **Smart Metadata Scrapers** | Extracts clean Instagram author handles, YouTube thumbnails, video durations, and OpenGraph tags automatically. | Native HTML parser (`Jsoup`) + lightweight scraping heuristics without needing user Instagram login. |
| **"Remind Me" Voice Intent Extraction** | When you say *"Remind me next Friday to review this"*, the AI creates an Android system Alarm / Notification. | Android `AlarmManager` / `WorkManager` triggered by parsed ISO date entities from the LLM. |
| **Proactive Resurfacing (Anti-Hoarding)** | Prevents items from being forgotten by showing a weekly "From your archives" notification. | Scheduled background worker picking 3 relevant unreviewed items per week. |
| **Duplicate & Near-Duplicate Detection** | Alerts you if you already saved that reel, channel, or link in the past. | URL normalization + vector cosine similarity check (> 0.95 threshold). |
| **Offline-First Hybrid Search** | Searches when offline using SQLite FTS5 (Keyword match), and syncs with vector semantic matching when online. | SQLite FTS5 full-text index + local vector cache. |
| **Export & Portability** | Export all notes, links, and transcripts to Markdown, Notion-compatible CSV, or Obsidian Vault. | Local JSON/Markdown ZIP generator. |

---

## 5. Technology Stack Selection & Evaluation

### 5.1 Technology Comparison Matrix

| Component | Selected Technology | Alternative Considered | Rationale for Selection |
| :--- | :--- | :--- | :--- |
| **Language & Platform** | **Kotlin (Native Android)** | Flutter / React Native | Native Android gives seamless NDK access for `whisper.cpp`, effortless Share Sheet Intent interception, low-latency background WorkManager, and superior memory management for AI models. |
| **UI Toolkit** | **Jetpack Compose + Material 3** | XML Layouts | Declarative, modern, reactive state management, seamless dynamic themes, rapid prototyping. |
| **On-Device STT** | **`whisper.cpp` via NDK (JNI)** | Android SpeechRecognizer / Cloud Whisper API | Cloud Whisper costs money per minute and leaks privacy; Android SpeechRecognizer requires network on many devices. `whisper.cpp` is 100% offline, free, and runs on ARM NEON. |
| **Vector Engine** | **Room (`item_embeddings`) + In-Memory Dot-Product `VectorStore`** | ObjectBox / `sqlite-vec` | Stores 768-dim unit float32 vectors in Room and executes exact cosine/dot-product scoring in milliseconds across a personal vault without native ANN dependencies. |
| **Relational Database** | **Room Database (SQLite + FTS4 Unicode61)** | Realm / SQLDelight | Official Android persistence with FTS4 external-content full-text search synced by Room triggers and fused via Reciprocal Rank Fusion (`HybridSearch`). |
| **Network & AI Client** | **OkHttp + `kotlinx.serialization`** | Ktor Client / Retrofit | Direct lightweight HTTP transport (`AiHttp`) with custom per-provider adapters (`GeminiChat`, `AnthropicChat`, `OpenAiCompatChat`, `GeminiEmbeddings`, `OpenAiCompatEmbeddings`). |
| **DI Framework** | **Google Dagger Hilt** | Koin | Standard Android DI, compile-time verification, native Jetpack ViewModel and WorkManager injection. |
| **Async & Concurrency** | **Kotlin Coroutines & StateFlow** | RxJava | Idiomatic Kotlin, structured concurrency, non-blocking UI. |
| **Media Playback** | **Jetpack Media3 (ExoPlayer)** | MediaPlayer | Handles streaming audio, local cached videos, reels playback with hardware acceleration. |
| **Image Loading** | **Coil 3 (Compose)** | Glide / Picasso | Modern, Kotlin-first, built natively for Jetpack Compose. |
| **Cloud Storage** | **Google Drive REST API v3** | Firebase Firestore / Supabase | Gives the user full ownership of their data in their personal Google Drive storage without running a backend server. |

---

## 6. Detailed System Architecture

### 6.1 Architectural Pattern
The project implements **Clean Architecture** with a strict unidirectional data flow (UDF) powered by **MVI (Model-View-Intent)**:

```
┌─────────────────────────────────────────────────────────────────────────────┐
│                            CLEAN ARCHITECTURE LAYERS                        │
└─────────────────────────────────────────────────────────────────────────────┘

  ┌─────────────────────────────────────────────────────────────────────────┐
  │                           PRESENTATION LAYER                            │
  │  - Jetpack Compose UI (Screens, Composables, Theme)                     │
  │  - ViewModels (UiState, UiIntent, UiEffect)                             │
  │  - ShareTargetActivity / MainActivity / NavigationGraph                 │
  └────────────────────────────────────┬────────────────────────────────────┘
                                       │
                                       ▼
  ┌─────────────────────────────────────────────────────────────────────────┐
  │                              DOMAIN LAYER                               │
  │  - Core Models: SavedItem, Folder, VoiceNote, VectorIndex, BYOKConfig   │
  │  - Use Cases:                                                           │
  │    * ProcessShareIntentUseCase                                          │
  │    * TranscribeVoiceNoteUseCase                                         │
  │    * AnalyzeAndCategorizeUseCase                                        │
  │    * SemanticSearchUseCase                                              │
  │    * SyncGoogleDriveUseCase                                             │
  └────────────────────────────────────┬────────────────────────────────────┘
                                       │
                                       ▼
  ┌─────────────────────────────────────────────────────────────────────────┐
  │                               DATA LAYER                                │
  │  - Repositories: SavedItemRepository, AIProviderRepository,             │
  │                  SyncRepository, SettingsRepository                     │
  │  - Local Data Sources:                                                  │
  │    * Room DB (SQLite + FTS5 tables)                                     │
  │    * ObjectBox / sqlite-vec (High-dimensional Vector Store)             │
  │    * EncryptedSharedPreferences (API keys in KeyStore)                  │
  │    * Internal Storage FilesDir (Audio recordings & cached media)        │
  │  - Remote Data Sources:                                                 │
  │    * LLM Remote Service (Gemini / OpenAI / Groq / Ollama API)           │
  │    * Embedding Remote Service (OpenAI / Gemini Embeddings API)          │
  │    * Metadata Scraper (Jsoup / OpenGraph parser)                        │
  │    * Google Drive API Service (OAuth2 + REST v3)                        │
  └─────────────────────────────────────────────────────────────────────────┘
```

### 6.2 Data Model Schema (Room & Vector Store)

Implemented in [`Entities.kt`](../app/src/main/java/com/willneedthis/app/core/database/entities/Entities.kt) (`AppDatabase` schema v1):

1. **`SavedItemEntity` (`saved_items`):** Stores `id`, `type` (`ItemType`), `url`, `normalizedUrl`, `title`, `author`, `description`, `siteName`, `thumbnailUrl`, `thumbnailPath`, `mediaPath`, `mediaMime`, `mediaDurationMs`, `fileName`, `fileSize`, `sharedText`, `folderId`, `folderLocked`, `userNote`, `aiIntent`, `aiSummary`, `aiAction`, `aiModel`, `aiStatus`, `aiError`, `ocrText`, `ocrDone`, `metadataDone`, `processingStep`, `reminderAt`, `isFavorite`, `isArchived`, `searchText`, `createdAt`, `updatedAt`.
2. **`SavedItemFts` (`saved_items_fts`):** External-content `@Fts4` index over `search_text` with `TOKENIZER_UNICODE61`.
3. **`VoiceNoteEntity` (`voice_notes`):** Stores `id`, `itemId`, `audioPath`, `durationMs`, `transcript`, `language`, `transcribedWith`, `transcriptStatus`, `waveform` (compacted 0–100 bars), `createdAt`.
4. **`FolderEntity` (`folders`):** Stores `id`, `name`, `nameKey` (unique case-insensitive index), `isAiGenerated`, `createdAt`.
5. **`TagEntity` (`item_tags`):** Many-to-one tags keyed on `(item_id, tag)`.
6. **`EmbeddingEntity` (`item_embeddings`):** Stores `itemId`, `model` (`"<PROVIDER>:<model>"`), `dims`, little-endian float32 `vector` bytes, `textHash`, `updatedAt`.

### 6.3 The AI Ingestion Prompt Pipeline

When an item is processed, the app constructs a structured JSON prompt to the configured LLM:

```json
{
  "system_instruction": "You are the cognitive organizer for 'Will Need This'. Given the user's saved item context and their transcribed voice note, analyze their intention, determine the best folder, generate 3-5 tags, and write a 1-sentence reminder of why they saved it.",
  "user_context": {
    "item_type": "INSTAGRAM_REEL",
    "url": "https://www.instagram.com/reel/C8xxx/",
    "scraped_title": "Lighting tutorial for dark moody desk setups",
    "scraped_author": "@studio_lighting",
    "transcribed_voice_note": "Add this to Video Projects, I want to copy this camera transition and lighting for my desk tour next month.",
    "existing_folders": ["Video Projects", "Tech Wishlist", "Coding Tips", "Cooking"]
  },
  "expected_output_format": {
    "recommended_folder": "Video Projects",
    "is_new_folder": false,
    "intent_summary": "Recreate camera transition and moody lighting for upcoming desk tour video.",
    "tags": ["lighting", "desk-tour", "camera-transition", "video-editing"],
    "action_item": "Test lighting setup before filming next month."
  }
}
```

---

## 7. Phased Implementation Roadmap

### Phase 1: Design Approval, Foundation & Ingestion Core
- [x] Project architecture blueprint & technical documentation (`docs/project_info.md`).
- [x] Install & configure Appllama UI skills (`appllama-usage`, `appllama-app-design-skill`) and Appllama MCP (`https://mcp.appllama.io/mcp`).
- [x] Generate UI screen mockups, iterate with user review, and archive approved UI screens in `docs/ui/`.
- [x] Initialize Android project with Jetpack Compose, Material 3, Navigation, and Hilt.
- [x] Configure Android `CaptureActivity` share target (`SEND`, `SEND_MULTIPLE`, `PROCESS_TEXT`) with translucent modal bottom sheet (`CaptureSheet`).
- [x] Implement `LinkClassifier` + `MetadataFetcher` (YouTube oEmbed & OpenGraph scraper with local thumbnail caching).
- [x] Implement `AppDatabase` (Room + FTS4 + DAOs) with repositories (`ItemRepository`, `FolderRepository`).

### Phase 2: "Record and Save" & Whisper.cpp Integration
- [x] Integrate `whisper.cpp` native C++ library via Android NDK / CMake (`third_party/whisper.cpp`, `whisper_jni.cpp`, `WhisperLib`).
- [x] Implement `WhisperModelManager` (catalog download via `DownloadManager` + local `.bin` model import & validation).
- [x] Build 16 kHz mono PCM `AudioRecorder` & `WavFile` utility.
- [x] Connect audio capture to local `WhisperEngine` transcription pipeline (`VoiceInput`).
- [x] Build animated live waveform mic UI and playback scrubber in `CaptureSheet` and `ItemDetailScreen`.

### Phase 3: BYOK AI Engine & Auto-Categorization
- [x] Implement AES-256-GCM API key storage in Android Keystore (`SecretStore`).
- [x] Build multi-provider LLM & embedding adapters (`GeminiChat`, `AnthropicChat`, `OpenAiCompatChat` for OpenAI/Groq/Ollama, `GeminiEmbeddings`, `OpenAiCompatEmbeddings`).
- [x] Construct structured JSON categorization, intent extraction, and reminder parsing (`Prompts`, `JsonExtract`).
- [x] Wire background execution via `WorkManager` (`ProcessItemWorker`, `SweepWorker`, `ReminderWorker`, `BackupWorker`).

### Phase 4: Vector Search & "Ask My Brain" Conversational UI
- [x] Implement on-device cosine/dot-product vector store (`VectorStore`, `VectorMath`) backed by Room `item_embeddings`.
- [x] Implement embedding indexing pipeline in `ItemPipeline`.
- [x] Implement hybrid retrieval (`HybridSearch`) fusing FTS4 keyword candidates + vector similarity via Reciprocal Rank Fusion.
- [x] Implement the "Ask My Brain" conversational retrieval screen (`AskScreen`, `AskViewModel`, `AskBrainUseCase`).

### Phase 5: Google Drive Backup, Media Polish & Verification
- [x] Integrate Google Sign-In & Google Drive REST v3 `appDataFolder` resumable backup/restore (`DriveAuth`, `DriveClient`, `BackupManager`).
- [x] Implement local ZIP archive export/import (`BackupManager`).
- [x] Integrate Google ML Kit on-device OCR (`OcrEngine`) for saved images/screenshots.
- [x] Media playback integration via Jetpack Media3 (`VoicePlayer`).
- [x] Complete unit tests (`testDebugUnitTest`: 37 tests across 9 suites), pass `lintDebug` & `lintVitalRelease`, and build `assembleDebug` + R8-minified `assembleRelease` APKs.
- [ ] Run end-to-end live flow checks on a hardware-accelerated Android emulator (`CaptureSheet` + Add sheet + BYOK/Drive).

---

## 8. Actual Project Directory Structure

```
will-need-this/
├── docs/
│   ├── project_info.md              # Complete System Specification
│   └── ui/                          # Approved UI screen mockups (01..07)
├── third_party/
│   └── whisper.cpp/                 # Upstream whisper.cpp submodule
├── app/
│   ├── src/
│   │   ├── main/
│   │   │   ├── cpp/                 # NDK CMakeLists.txt + whisper_jni.cpp
│   │   │   ├── java/com/willneedthis/app/
│   │   │   │   ├── core/            # ai, audio, database, files, metadata, notifications, ocr, search, security, settings, sync, vector, whisper
│   │   │   │   ├── data/repository/ # ItemRepository, FolderRepository, FolderMatcher
│   │   │   │   ├── di/              # Hilt AppModule
│   │   │   │   ├── domain/          # ItemType/VaultFilter + SaveCaptureUseCase, ItemPipeline, AskBrainUseCase
│   │   │   │   ├── presentation/    # theme, util, components, common, navigation, vault, capture, ask, folders, collection, detail, settings
│   │   │   │   ├── work/            # WorkScheduler + HiltWorkers
│   │   │   │   ├── MainActivity.kt
│   │   │   │   └── WillNeedThisApp.kt
│   │   │   └── AndroidManifest.xml
│   │   └── test/                    # JVM unit tests
│   ├── proguard-rules.pro
│   └── build.gradle.kts
├── gradle/libs.versions.toml
├── build.gradle.kts
└── settings.gradle.kts
```

---
*Document Version: 1.2.0*  
*Last Updated: 2026-11-28*
