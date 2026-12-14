# StoryCast 1.0.0

Offline Android book reader with Pocket TTS synthesis and WAV voice cloning, narrator/character voice casting, EPUB/TXT import, English dialogue attribution, speaker corrections and saved reading position.

Download **StoryCast.apk** below. Requires Android 8+ and an ARM64 device. This first release is debug-signed; future production signing will require an uninstall when changing the signing key.

After installation, open **Voice studio**, import a compatible model ZIP, then import WAV recordings. Model weights are a separate one-time download; no network or account is needed for subsequent synthesis. There are no application usage quotas. Hardware memory, storage and model compatibility still apply.

Model packs: https://github.com/The-unknown-Shadowman/PocketTTS-Android-Engine/releases/tag/v0.5.5

Dialogue detection is heuristic and supports English speech tags with straight/curly double quotes. Review and correct ambiguous Dialogue passages. DRM-protected EPUBs are unsupported.

Build and JVM tests run in GitHub Actions. Physical-device speech quality, cloning latency and hardware compatibility require device testing and are not established by compilation.
