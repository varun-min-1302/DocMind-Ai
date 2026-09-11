<div align="center">
<img width="1200" height="475" alt="GHBanner" src="https://ai.google.dev/static/site-assets/images/share-ais-513315318.png" />
</div>

# Run and deploy your AI Studio app

This contains everything you need to run your app locally.

View your app in AI Studio: https://ai.studio/apps/90129a54-7b06-4163-9095-b53394056a01

## Run Locally

**Prerequisites:**  [Android Studio](https://developer.android.com/studio)


1. Open Android Studio
2. Select **Open** and choose the directory containing this project
3. Allow Android Studio to fix any incompatibilities as it imports the project.
4. Create a file named `.env` in the project directory and set `GEMINI_API_KEY` in that file to your Gemini API key (see `.env.example` for an example)
5. Remove this line from the app's `build.gradle.kts` file: `signingConfig = signingConfigs.getByName("debugConfig")`
6. Run the app on an emulator or physical device
7. If you have already published your app in AI Studio, please [request upload key reset](https://support.google.com/googleplay/android-developer/answer/9842756#zippy=%2Crequest-an-upload-key-reset) in Google Play Console.

## Engineering update (September 2026)

The current working tree includes the first hardening pass:

- Chat sessions are created dynamically instead of assuming session ID `1`.
- Clearing chat creates a fresh session and the message collector follows the active session.
- PINs are stored as salted PBKDF2-HMAC-SHA256 hashes; legacy plaintext PINs are migrated on successful verification.
- The development unlock bypass is visible only in debug builds.
- Category creation now persists through the repository.
- Imported documents are copied into app-private persistent storage instead of relying on temporary cache files.
- Image imports use ML Kit OCR instead of placeholder text.
- PDF imports are copied locally, rendered page-by-page with Android `PdfRenderer`, and OCR'd with ML Kit.
- Text imports are read directly.
- Real file size and page count are recorded.
- RAG chunks are page-aware, bounded, and overlapping rather than treating every document as one page.
- OCR failures are reported as failures rather than fabricated successful text.

Known next steps: encrypted-at-rest database/file storage, real embeddings/vector retrieval, robust date/entity extraction, transactional ingestion, background indexing/notifications, and comprehensive tests.
