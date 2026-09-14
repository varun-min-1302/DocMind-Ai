# DocMind AI

> Private documents. Smarter search.

DocMind AI is an Android-first personal document vault designed for privacy-conscious document organization, fast search, and on-device intelligence. It lets you store documents locally, extract text with optical character recognition (OCR), search across files using keyword and semantic retrieval, and ask questions about your documents with strict source citations.

---

## Overview

DocMind AI provides a private, self-contained document repository on your Android device:

- **Local Storage**: Documents are copied into app-private storage, isolating them from other apps.
- **Text Extraction**: On-device OCR processes images and multi-page PDFs page-by-page.
- **Smart Retrieval**: Combines keyword search (FTS4) with dense semantic search (all-MiniLM-L6-v2 ONNX embeddings).
- **Document Q&A**: Ask questions about your personal vault with strict citation validation back to source pages.
- **Vault Security**: Fails-closed authentication using salted PBKDF2-HMAC-SHA256 PIN hashing, biometric authentication, and auto-lock.
- **Privacy-First AI**: Runs fully offline by default. Optional Cloud Gemini synthesis requires explicit user configuration and Android Keystore protection.

---

## Features

### Private Document Vault
- **App-Private Storage**: Documents are securely copied to application-internal storage (context.filesDir/documents/), preventing access by third-party applications.
- **Document Management**: View, favorite, share, rename, categorize, and delete imported documents.
- **Category Organization**: Group documents by user-defined categories (e.g., Invoices, Identity, Medical, Tax) with automatic document counting.
- **Document Viewer**: Integrated viewer supporting plain text, structured text, and multi-page PDFs with page navigation.

### OCR & Text Extraction
- **Image OCR**: Google ML Kit Text Recognition extracts text from camera scans and imported photos.
- **PDF Extraction**: Android PdfRenderer renders PDF pages individually for page-accurate OCR and text capture.
- **Page-Aware Chunking**: Text is segmented into bounded, overlapping chunks tagged with document ID, page number, and chunk index.
- **Accurate Metadata**: Real file size, page count, MIME type, and creation/import dates are recorded from actual files.

### Smart Search
- **Keyword Search**: SQLite FTS4 virtual table with Porter stemmer tokenization for fast lexical matching.
- **Semantic Search**: On-device 384-dimensional dense vector embeddings generated via ll-MiniLM-L6-v2 running on ONNX Runtime Mobile.
- **Hybrid Retrieval**: Merges keyword and semantic results using Reciprocal Rank Fusion (RRF, k=60).
- **Heuristic Reranking**: Boosts results based on query term coverage, title matching, and document recency.

### AI Assistant & Citations
- **Local Offline Synthesis**: Formulates grounded answers using retrieved vault chunks without sending data over the network.
- **Optional Cloud Gemini**: Explicitly configured Google Gemini provider for higher-capacity reasoning when desired.
- **Bounded Context**: RAG context builder strictly limits chunk inclusion to prevent prompt overflow.
- **Citation Validation**: Every AI claim is checked against source document chunks; unverified citations are flagged or rejected.
- **Zero Silent Fallback**: If Cloud AI is unavailable or unconfigured, DocMind never silently routes document text elsewhere.

### Vault Security
- **PIN Protection**: 4-digit security PIN hashed using salted PBKDF2-HMAC-SHA256 with 100,000 iterations. Plaintext PINs are never stored.
- **Biometric Authentication**: Fingerprint and Face Unlock support via Android's BiometricPrompt.
- **Two-Tier Authentication**: Biometric-first with automatic PIN fallback when both mechanisms are enabled.
- **Auto-Lock Timeout**: Automatically locks the vault after 1, 5, 15, or 30 minutes in the background, or immediately upon leaving the app.
- **Keystore-Backed Secrets**: User-provided cloud API keys are encrypted with AES-256-GCM using hardware-backed keys in the Android Keystore.
- **Fail-Closed Design**: No debug bypasses exist; locked state prevents access to documents, search, and assistant navigation.

### Appearance & Personalization
- **6 Color Palettes**: DocMind (Default Blue), Ocean, Lavender, Forest, Sunset, and Monochrome - all styled to Material 3 Expressive standards.
- **Theme Modes**: System default, Light mode, and Dark mode.
- **Dynamic Color**: Supports Android 12+ wallpaper-derived colors (Material You) with an instant toggle.

---

## Privacy & Security Model

DocMind AI is architected with clear boundaries between offline operations and optional cloud services:

| Dimension | Local Mode (Default) | Cloud Mode (Optional) |
|---|---|---|
| **Document Storage** | On-device app-private storage | Never uploaded |
| **OCR & Chunking** | On-device (ML Kit + Android PdfRenderer) | Never uploaded |
| **Embedding Generation** | On-device (ll-MiniLM-L6-v2 ONNX) | Never uploaded |
| **Vector Search** | On-device SQLite + cosine similarity | Never uploaded |
| **Answer Synthesis** | On-device rule-based synthesis | Bounded context sent to Gemini |
| **Network Access** | Zero network calls | HTTPS to Gemini API endpoint only |
| **API Key Storage** | N/A | AES-256-GCM via Android Keystore |

> **Important Notes on Data Protection:**
> - DocMind stores documents in Android's app-private internal storage sandbox. While protected from other apps by the OS, documents are not encrypted individually at rest on filesystem level.
> - Full encryption at rest via SQLCipher is planned for a future release (see Roadmap).
> - There is **no silent fallback** from local to cloud: if Cloud AI is selected but fails (e.g., no network, missing key), DocMind reports the failure rather than silently redirecting data.

---

## Installing DocMind

DocMind APKs are distributed directly through GitHub Releases for testing.

### Steps for Testers

1. Navigate to the project's **GitHub Releases** page.
2. Select the latest release (e.g., 0.1.0).
3. Under **Assets**, download DocMind-v0.1.0.apk (or pp-debug.apk).
4. Open the downloaded file on your Android device running **Android 7.0 (Nougat, API 24)** or higher.
5. If Android displays a prompt to allow installation from unknown sources, enable permission for your browser or file manager.
6. Open DocMind AI from your app drawer.
7. Configure your desired PIN, biometric, and appearance settings under **Settings & Vault**.

---

## Updating DocMind

When a newer version is published:

1. Download the new release APK from GitHub Releases.
2. Install it directly over the existing DocMind installation.

**Update Safety:**
- Updates preserve your documents, categories, and chat history provided the APK is signed with the same key, shares the same application ID (`com.aistudio.docmindai.vxrqpt`), and uses a higher `versionCode`.
- DocMind uses sequential Room database migrations (MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4). Data is never dropped during standard upgrades.

---

## GitHub Release Format

Releases follow semantic versioning:

`
v0.1.0
v0.1.1
v0.2.0
`

Release assets:
`
DocMind-v0.1.0.apk
`

Release notes follow the standard changelog structure:
`markdown
## What's Changed
### Added
- Feature description
### Changed
- Refinement description
### Fixed
- Bug fix description
### Security
- Security improvement description
### Known Issues
- Documented edge cases or limitations
`

---

## Development Setup

### Prerequisites
- **Android Studio**: Ladybug (2024.2+) or newer recommended
- **Android SDK**: API Level 36 (compileSdk = 36, 	argetSdk = 36, minSdk = 24)
- **JDK**: Java 17 or Java 21 compatible with Android Gradle Plugin 9.1+
- **Physical Device or Emulator**: Android 7.0+ (API 24+)

### Getting Started

1. Clone the repository:
   `ash
   git clone <YOUR_GITHUB_REPOSITORY_URL>
   cd docmind-ai-phase1-2
   `

2. Open the folder in Android Studio.
3. Allow Gradle to synchronize dependencies.
4. Connect an Android device with USB debugging enabled, or start an emulator.
5. Run the pp configuration (Shift + F10 or the Run button).

> **Note on API Keys:** You do **not** need an API key or .env file to build, run, or test DocMind. Local offline document intelligence works entirely out of the box. If you wish to test Cloud Gemini, enter your key inside the app under **Settings -> AI & Privacy**.

---

## Build Commands

DocMind uses the standard Gradle wrapper (./gradlew on Linux/macOS, .\gradlew on Windows):

`ash
# Run all unit and Robolectric tests
./gradlew test

# Run Android lint checks
./gradlew lint

# Build debug APK
./gradlew assembleDebug
# Output: app/build/outputs/apk/debug/app-debug.apk

# Build release APK
./gradlew assembleRelease
# Output: app/build/outputs/apk/release/app-release-unsigned.apk
# (or app-release.apk if signing environment variables are configured)
`

### Release Signing Configuration

To build a signed release APK for distribution, set the following environment variables:

`ash
export KEYSTORE_PATH="/path/to/your-release-key.jks"
export STORE_PASSWORD="your-keystore-password"
export KEY_ALIAS="your-key-alias"
export KEY_PASSWORD="your-key-password"

./gradlew assembleRelease
`

If these environment variables are not set, Gradle builds pp-release-unsigned.apk, which can be signed manually using Android SDK pksigner.

---

## Project Architecture

`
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
│   └── work/                     # EmbeddingIndexWorker (background WorkManager chunk embedding)
├── domain/
│   ├── model/                    # Domain models (DocumentItem, CategoryItem, ChatMessage, AttentionItem)
│   └── repository/               # Interfaces for DocumentRepository, ChatRepository
├── presentation/
│   ├── assistant/                # AI Chat assistant screen & ViewModel
│   ├── categories/               # Category management screen
│   ├── documents/                # Chronological Files-by-Google style documents list
│   ├── expiry/                   # Document expiry alerts screen
│   ├── home/                     # Vault overview, quick actions, attention cards, categories
│   ├── navigation/               # NavGraph (Screen routing, bottom navigation bar, lock screen gate)
│   ├── scanner/                  # Camera scan & document import flow
│   ├── search/                   # Hybrid search screen with instant query & filters
│   ├── security/                 # LockScreen (VaultAuthState-driven authentication UI)
│   ├── settings/                 # SettingsScreen (Vault security, appearance, AI provider, diagnostics)
│   └── viewer/                   # Document viewer screen & text display
└── ui/theme/
    ├── Color.kt                  # Base color definitions for all 6 M3 palettes
    ├── Palettes.kt               # Light and Dark ColorScheme definitions & swatch helper
    ├── Theme.kt                  # DocMindTheme root composable with dynamic color & system bars
    ├── Type.kt                   # Typography definitions
    ├── Shape.kt                  # Shape tokens
    └── Spacing.kt                # CompositionLocal spacing tokens
`

---

## Search & AI Architecture

`
User Query
    │
    ├──► [FTS4 Keyword Search] ──────────► Top-K BM25 Ranked Chunks ──┐
    │                                                                  │
    └──► [all-MiniLM-L6-v2 ONNX Engine] ─► Dense Vector Similarity ───┴──► [Reciprocal Rank Fusion (RRF)]
                                                                               │
                                                                               ▼
                                                                   [Heuristic Reranking]
                                                                   (title, overlap, recency)
                                                                               │
                                                                               ▼
                                                                   [Bounded RAG Context]
                                                                               │
                                                                               ▼
                                                                   [AI Synthesis Provider]
                                                                   (Local Offline or Gemini)
                                                                               │
                                                                               ▼
                                                                   [Citation Validation]
                                                                               │
                                                                               ▼
                                                                      Verified Response
`

---

## Data Integrity Principle

DocMind AI adheres to a strict real-data standard:

- **No Demo Documents**: The production application ships with zero mock, seed, or placeholder documents.
- **Real Metadata**: All file sizes, timestamps, and page counts reflect genuine file properties.
- **Isolated Test Fixtures**: Synthetic test data, test documents, and mock embeddings exist strictly within pp/src/test/ and are never packaged into application releases.

---

## Testing

The project maintains comprehensive automated test coverage across all subsystems:

`ash
./gradlew test
`

**244 automated unit, Robolectric, and benchmark tests** verify:

| Test Area | Key Coverage |
|---|---|
| **Database Migrations** | MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4 schema evolution & data preservation |
| **Lexical Search** | SQLite FTS4 virtual table sync, prefix queries, Porter stemming |
| **Embeddings & ONNX** | WordPieceTokenizer, OnnxEmbeddingEngine, token truncation, vector normalization |
| **Hybrid Retrieval** | Reciprocal Rank Fusion (k=60), tie-breaking, score combination |
| **Reranking & Calibration** | Heuristic reranker ablation channels, regression tests, latency benchmarks |
| **RAG & Citations** | Bounded context construction, strict citation validator, quote matching |
| **Security & Auth** | Salted PBKDF2 PIN verification, lock-on-leave, auto-lock timeout, retry flow |
| **Keystore Storage** | SecureApiKeyStorage encryption, persistence, and key rotation |
| **AI Privacy** | Zero-silent-cloud-fallback enforcement, explicit provider selection |
| **Background Indexing** | EmbeddingIndexWorker WorkManager execution, chunk batching |
| **Theme System** | 19 preference scenarios, cross-instance synchronization, dynamic color overrides |

---

## Known Limitations

- **Storage-Level Encryption**: Documents are protected by the Android sandbox rather than full filesystem-level or database-level encryption (e.g., SQLCipher).
- **Background Indexing Variation**: On some heavily customized Android skins (e.g., aggressive battery savers), WorkManager background embedding generation may be deferred until the device is charging.
- **Large Vault Scaling**: Embedding similarity searches are currently computed in-memory across candidate chunks. Extremely large document collections (10,000+ chunks) may experience higher retrieval latency on low-end hardware.
- **Cloud AI Rate Limits**: When Cloud Gemini is enabled, usage is subject to the quotas and rate limits of the user's Google Gemini API key.

---

## Roadmap

- [ ] **SQLCipher Integration**: Transparent encryption at rest for the Room database and chunk tables.
- [ ] **Encrypted Backup & Export**: Password-protected vault backup and restore.
- [ ] **Expanded File Support**: Direct import for OpenDocument Text (.odt) and rich text (.rtf).
- [ ] **HNSW Vector Indexing**: High-dimensional vector indexing for sub-millisecond retrieval on large vaults.
- [ ] **GitHub Actions CI/CD**: Automated release build and asset uploading on release tags.

---

## License

A software license decision for this project is currently pending.

---

## Contributing

1. Fork or branch from main.
2. Make your focused modifications.
3. Ensure all tests and lint checks pass cleanly:
   `ash
   ./gradlew test
   ./gradlew lint
   `
4. Submit a Pull Request with a clear description of the change.
