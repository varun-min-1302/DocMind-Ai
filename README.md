# DocMind AI

> Private documents. Smarter search.

An Android-first private document vault with on-device OCR, semantic search, grounded AI assistance, and strong local-first privacy.

[![Platform](https://img.shields.io/badge/Platform-Android-3DDC84?style=flat-square&logo=android&logoColor=white)](https://android.com)
[![Language](https://img.shields.io/badge/Language-Kotlin-7F52FF?style=flat-square&logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![UI](https://img.shields.io/badge/UI-Jetpack%20Compose-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white)](https://developer.android.com/jetpack/compose)
[![Design](https://img.shields.io/badge/Design-Swiss%20Archival%20M3-D94E28?style=flat-square)](https://m3.material.io)
[![Min SDK](https://img.shields.io/badge/Min%20SDK-24%20(Android%207.0)-informational?style=flat-square)](https://developer.android.com)
[![Target SDK](https://img.shields.io/badge/Target%20SDK-36-informational?style=flat-square)](https://developer.android.com)
[![Architecture](https://img.shields.io/badge/Architecture-Clean%20%2F%20Offline--First-blue?style=flat-square)](https://developer.android.com/topic/architecture)
[![Latest Release](https://img.shields.io/badge/Release-v1.1.0-success?style=flat-square)](https://github.com/varun-min-1302/DocMind-Ai/releases)

---

## Product Showcase

> *All screenshots below are rendered in clean test environments with zero personal user documents.*

| Swiss Archival · Light Vault | Swiss Archival · Dark Vault |
| :---: | :---: |
| <img src="docs/screenshots/vault_home.png" width="360" alt="DocMind AI Home Vault Light Mode" /> | <img src="docs/screenshots/vault_home_dark.png" width="360" alt="DocMind AI Home Vault Dark Mode" /> |

| Documents Archive | Hybrid Search Vault | Grounded AI Assistant |
| :---: | :---: | :---: |
| <img src="docs/screenshots/vault_documents.png" width="280" alt="DocMind Documents Archive with Liquid Glass Nav" /> | <img src="docs/screenshots/vault_search.png" width="280" alt="Hybrid Lexical and Semantic Search" /> | <img src="docs/screenshots/vault_ai_assistant.png" width="280" alt="Ask Vault Grounded AI Assistant" /> |

| Collections & Folders | Vault Security & Appearance | Brand Identity · Indexed Monogram |
| :---: | :---: | :---: |
| <img src="docs/screenshots/vault_categories.png" width="280" alt="Archival Collections and Categories" /> | <img src="docs/screenshots/vault_settings_security.png" width="280" alt="Vault Security, Biometrics, and Swiss Themes" /> | <img src="docs/screenshots/vault_logo_concept.png" width="280" alt="DocMind Indexed Monogram Adaptive Logo" /> |

---

## What is DocMind?

DocMind is a private Android document vault built around one core idea:

**Your documents should be easy to store, understand, and find without giving up control of your personal data.**

- **Import Documents**: Store PDFs, Word documents, text files, and images inside an app-private vault isolated from other apps.
- **Extract Text Locally**: High-accuracy on-device OCR extracts text from camera scans and multi-page PDFs page-by-page.
- **Search by Meaning or Keywords**: Combines SQLite FTS4 lexical matching with 384-dimensional dense semantic embeddings (`all-MiniLM-L6-v2` via ONNX Runtime).
- **Ask Grounded Questions**: Inquire about invoices, agreements, or notes and receive answers synthesized directly from your vault.
- **Verify Source Citations**: Every AI claim points back to exact source documents, page numbers, and chunk snippets.
- **Protect Your Vault**: Hardware-backed biometric authentication, salted PBKDF2-HMAC-SHA256 PIN hashing, and auto-lock timeout.
- **Optionally Use Cloud Gemini**: Connect your personal Google Gemini API key with AES-256 Android Keystore encryption for advanced cloud reasoning — with zero silent fallback.

---

## Feature Overview

| Feature Area | Capabilities | Technology Stack |
|---|---|---|
| 🔒 **Private Vault** | App-private storage sandbox, folder/category management, document preview, favorites, sharing, and batch operations. | Android Internal Storage, ContentProvider, SAF |
| 📝 **On-Device OCR** | Page-by-page optical character recognition from scans and camera captures; bounded, overlapping chunking. | Google ML Kit Text Recognition, Android `PdfRenderer` |
| 🔎 **Smart Hybrid Search** | Blended lexical BM25/FTS4 + dense semantic retrieval with Reciprocal Rank Fusion (RRF, $k=60$) and heuristic reranking. | SQLite FTS4, ONNX Runtime Mobile (`all-MiniLM-L6-v2`) |
| 🤖 **AI Assistant** | Local extractive Q&A pipeline running entirely offline; optional Cloud Gemini with user-provided key. | Local Rule-based Synthesis, Google Generative AI SDK |
| 📚 **Source Citations** | Strict citation validation engine ensuring every statement references a retrieved document chunk. | Bounded Context Builder, Snippet Matcher |
| 🛡 **Vault Security** | 4-digit PIN (salted PBKDF2-HMAC-SHA256, 100k iterations), BiometricPrompt, background auto-lock (1m/5m/15m/30m). | Android Keystore, `BiometricManager`, `ProcessLifecycleOwner` |
| 🎨 **Swiss Archival UI** | Dual-mode Alabaster Light (`#F7F5F0`) & Warm Charcoal Dark (`#121211`) aesthetic, International Orange accents (`#D94E28`), floating Liquid Glass bottom bar, retained tab architecture, compact AI composer pill, and Concept 01 adaptive monogram. | Jetpack Compose, Custom `SwissArchivalTokens`, `RetainedTabsHost` |
| 📅 **Intelligence & Sorting** | Expiry tracking, storage breakdown analytics, chronological day bucketing, alphabetical A–Z/Z–A sorting, file size tiers. | Room SQLite v4, `DocumentGroupingUtils` |

---

## How DocMind Works

```mermaid
flowchart LR
    A[Documents / Images] --> B[OCR & Text Extraction]
    B --> C[Page-Aware Chunks]
    C --> D[FTS4 Lexical Index]
    C --> E[MiniLM Vector Embeddings]
    D --> F[Hybrid Retrieval Engine]
    E --> F
    F --> G[Reciprocal Rank Fusion + Reranking]
    G --> H[Bounded RAG Context]
    H --> I[AI Provider: Local or Cloud]
    I --> J[Citation Validation]
    J --> K[Grounded Answer + Source Badges]
```

### Retrieval & Ingestion Pipeline
1. **Ingestion & OCR**: Files imported into DocMind are copied into app-private storage (`filesDir/documents/`). If the document is an image or PDF, Google ML Kit and Android's `PdfRenderer` extract text page by page.
2. **Chunking**: Extracted text is split into bounded chunks (max 500 characters with 100-character overlap) preserving document ID and page index.
3. **Dual Indexing**:
   - **Lexical**: Stored in a Room SQLite `documents_fts` FTS4 virtual table with Porter stemmer tokenization.
   - **Semantic**: Embedded into 384-dimensional dense vectors using `all-MiniLM-L6-v2` executed via ONNX Runtime Mobile.
4. **Hybrid Retrieval**: Queries execute parallel FTS4 and cosine similarity searches. Results are merged via Reciprocal Rank Fusion ($RRF(d) = \sum \frac{1}{60 + r_i}$) and reranked using lexical coverage and recency weighting.
5. **Grounded Synthesis**: Retrieved chunks are injected into a token-bounded RAG context window. The active AI provider produces a response that is verified against source chunks before display.

---

## Privacy & Security Architecture

DocMind is designed from the ground up to respect user privacy:

| Dimension | Local Mode (Default) | Cloud Mode (Optional) |
|---|---|---|
| **Document Storage** | On-device app-private storage | Never uploaded |
| **OCR & Text Extraction** | On-device (ML Kit + `PdfRenderer`) | Never uploaded |
| **Embedding Generation** | On-device (`all-MiniLM-L6-v2` ONNX) | Never uploaded |
| **Lexical & Semantic Search** | On-device SQLite FTS4 + vector math | Never uploaded |
| **Answer Synthesis** | On-device rule-based synthesis | Bounded context sent to Gemini API |
| **Network Access** | Zero network calls | HTTPS to Google Gemini API only |
| **API Key Storage** | N/A | AES-256-GCM encrypted in Android Keystore |

> [!IMPORTANT]
> - **Zero Silent Fallback**: If Cloud AI is selected but fails (e.g. no internet connection or missing API key), DocMind never silently sends data elsewhere or degrades without informing the user.
> - **Zero Telemetry**: DocMind contains no third-party analytics, telemetry SDKs, or advertising libraries.

---

## Installing DocMind

Pre-built APKs are distributed directly through **GitHub Releases**.

### Steps for Testers
1. Navigate to the project's [GitHub Releases](https://github.com/varun-min-1302/DocMind-Ai/releases) page.
2. Download the latest `DocMind-v1.1.0.apk`.
3. Open the downloaded APK on your Android device running **Android 7.0 (API 24)** or higher.
4. When prompted by Android, allow installation from unknown sources for your browser or file manager.
5. Launch **DocMind AI** from your home screen.

---

## In-App Update Mechanism

DocMind features a built-in, lightweight update checker:
- **Automatic Check**: Checks the GitHub Releases API once every 24 hours in the background. Completely offline-safe and non-blocking.
- **In-App Notification**: Displays an `UpdateBanner` on the home vault screen when a newer release is published on GitHub.
- **Release Details**: Tapping **View update** presents the changelog and provides an **Update now** button that opens the verified GitHub APK download link in your browser.
- **Manual Check**: You can check anytime under **Settings & Vault -> About DocMind AI -> Check for updates**.
- **Dismissal Memory**: Dismissing an update notification silences it for that version tag while still notifying you if a newer version is released later.

---

## Development & Build Setup

### Prerequisites
- **Android Studio**: Ladybug (2024.2+) or newer recommended
- **Android SDK**: API Level 36 (`compileSdk = 36`, `targetSdk = 36`, `minSdk = 24`)
- **JDK**: Java 17 or Java 21 compatible with Android Gradle Plugin 9.1+
- **Physical Device or Emulator**: Android 7.0+ (API 24+)

### Building from Source

```bash
# Clone the repository
git clone https://github.com/varun-min-1302/DocMind-Ai.git
cd DocMind-Ai

# Run the complete test suite (268+ tests)
./gradlew testDebugUnitTest

# Build debug APK
./gradlew assembleDebug
# Output: app/build/outputs/apk/debug/app-debug.apk

# Build release APK
./gradlew assembleRelease
# Output: app/build/outputs/apk/release/app-release-unsigned.apk
```

---

## Project Structure

```
com.example/
├── MainActivity.kt               # Single activity entry point with edge-to-edge & theme wiring
├── data/
│   ├── ai/                       # AIProvider (Local rule-based, Cloud Gemini, AIProviderManager)
│   ├── embedding/                # ONNX Runtime embedding engine (all-MiniLM-L6-v2) & WordPiece tokenizer
│   ├── ingestion/                # DocumentIngestionManager, file copying, PDF renderer, ML Kit OCR
│   ├── local/
│   │   ├── dao/                  # Room DAOs (DocumentDao, CategoryDao, ChatDao)
│   │   ├── database/             # DocMindDatabase (v4 with MIGRATION_1_2, 2_3, 3_4)
│   │   └── entity/               # Entities (Document, Chunk, FTS4, Category, Tag, Chat, Citation)
│   ├── preferences/              # AppPreferences (ThemeMode, AppColorTheme, DynamicColor, DocumentPrefs)
│   ├── repository/               # DocumentRepositoryImpl, ChatRepositoryImpl
│   ├── retrieval/                # HybridRetrievalService, ReciprocalRankFusion, HeuristicReranker, CitationValidator
│   ├── security/                 # SecurityManager (PBKDF2 PIN hashing, BiometricPrompt, VaultAuthState)
│   │                             # SecureApiKeyStorage (Android Keystore AES-256-GCM)
│   ├── storage/                  # StorageUtils (breakdown of vault, database, cache, models)
│   ├── update/                   # SemVer parser, GitHubReleaseClient, UpdateRepository, models
│   └── work/                     # EmbeddingIndexWorker (background WorkManager chunk embedding)
├── domain/
│   ├── model/                    # Domain models (DocumentItem, CategoryItem, ChatMessage, AttentionItem)
│   └── repository/               # Interfaces for DocumentRepository, ChatRepository
└── presentation/
    ├── assistant/                # AI Chat assistant screen & ViewModel
    ├── categories/               # Category management screen
    ├── components/               # UpdateBanner, UpdateDetailsDialog, shared UI components
    ├── documents/                # Chronological & sorted Files-by-Google style documents list
    ├── expiry/                   # Document expiry alerts screen
    ├── home/                     # Vault overview, quick actions, attention cards, categories
    ├── navigation/               # NavGraph (Screen routing, bottom navigation bar, lock screen gate)
    ├── scanner/                  # Camera scan & document import flow
    ├── search/                   # Hybrid search screen with instant query & filters
    ├── security/                 # LockScreen (VaultAuthState-driven authentication UI)
    ├── settings/                 # SettingsScreen (Vault security, appearance, AI provider, update checker)
    └── viewer/                   # Document viewer screen & text display
```

---

## Roadmap

- [x] Phase 1 & 2: Local Document Vault, Categories, Multi-page PDF viewer
- [x] Phase 3: Room Database v4, SQLite FTS4, ONNX MiniLM Embeddings, Hybrid RRF Search, Grounded Citations
- [x] Phase 4: Material 3 Expressive UI, Vault Storage Intelligence, Biometric/PIN Hardening, 6 Color Themes
- [x] Phase 5: Standalone GitHub Repository, In-App GitHub Release Update Checker, Document Sorting Engine
- [x] Phase 5.1 (`v1.1.0`): Swiss Archival Dual-Mode Redesign, Liquid Glass Navigation, Retained Tab Host, Concept 01 Indexed Monogram & Splash Screen
- [ ] Phase 6: Full Database Encryption at Rest via SQLCipher
- [ ] Phase 7: Local Small Language Model (SLM) on-device synthesis via MediaPipe / ExecuTorch

---

## Contributing

Contributions are welcome! If you find a bug or have a suggestion:
1. Fork the repository.
2. Create a descriptive feature branch (`git checkout -b feature/my-feature`).
3. Commit your changes with clear messages (`git commit -m "feat: add my feature"`).
4. Verify all tests pass (`./gradlew testDebugUnitTest`).
5. Open a Pull Request on GitHub.

---

## License

This project is distributed under the Apache License, Version 2.0. See [LICENSE](LICENSE) for details.
