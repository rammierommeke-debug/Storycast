# StoryCast

Android audiobook reader with bundled Pocket TTS native inference. Android 8+, ARM64.

1. Install StoryCast.apk from Releases.
2. Open Voice studio. Import a model ZIP from [Pocket TTS language packs](https://github.com/The-unknown-Shadowman/PocketTTS-Android-Engine/releases/tag/v0.5.5).
3. Import WAV reference recordings in Voice studio to create custom voices.
4. Return to StoryCast, import an EPUB or TXT, and assign voices to Narrator and the detected cast.
5. Play; pause, seek and resume are supported. Tap passage previews to correct speakers.

Books, voices and progress stay in app-private storage. There is no INTERNET permission, account, subscription or synthesis quota. Model packs are separate downloads and must be imported once. Voice cloning uses the imported WAV as conditioning, with no training or remote service. Use recordings you are authorised to use.

Detection is an offline English heuristic, not a language model: double-quoted dialogue plus nearby said/asked/replied/whispered/shouted tags. Uncertain speech is Dialogue. Corrections persist per passage. EPUB reading follows OPF spine order, rejects encrypted books and limits expanded archives to 32 MB. TXT supports UTF-8 and BOM-marked UTF-16. Reading stops when leaving the app.

## Build and verification

Java 17, Android SDK 35, NDK 27.2.12479018, CMake 3.22.1.

```sh
bash scripts/prepare_android_native_deps.sh
bash gradlew :app:testDebugUnitTest :app:assembleDebug :app:lintDebug
```

GitHub Actions runs tests, lint and native APK compilation on every push. Tags beginning with v publish StoryCast.apk and its SHA-256 checksum. Published APKs are release-signed using the persistent StoryCast key stored in GitHub Actions secrets. The CI reports establish parser/attribution correctness and compilation, not physical-device synthesis quality or performance.

## Credits and licensing

The bundled MIT [Pocket TTS Android engine](https://github.com/The-unknown-Shadowman/PocketTTS-Android-Engine) is imported at commit 65e82329f97c52b2e3266b766da8bffc24f60e64. StoryCast adds the book reader and casting interface. Original engine settings remain available in Voice studio. PocketTTS.cpp, Sonic, SentencePiece and ONNX Runtime retain their upstream notices; see THIRD_PARTY_NOTICES.md and vendor licences. Kyutai Pocket TTS model weights have separate terms in MODEL_LICENSE.md and VOICE_ATTRIBUTION.md. No model weights or personal recordings are distributed in this APK.

