# Lucky AI multi-device platform plan

## Product direction
Lucky AI must work from Android phones and desktop/laptop browsers (Windows, macOS, and Linux) without creating separate, incompatible user data stores. Android remains the first release target. The PC companion is a planned platform, not a feature to advertise as already available.

## Platform layout
- Android app: native permissions, voice, screen capture, local encrypted credentials, optional offline inference.
- PC companion: responsive web application usable in Chrome, Edge, Firefox, and Safari; later optional desktop packaging (for example, Tauri/Electron) only if needed.
- Shared backend/API: authentication, conversation orchestration, model routing, project workspace, APK build jobs, artifact metadata, sync and account settings.
- Build workers: isolated cloud jobs (GitHub Actions initially) for Android APK builds. Never execute untrusted project code inside the Android app or shared API process.
- Local PC build: optional Android Studio/Gradle workflow for users who choose to install the Android toolchain.

## Compatibility contract
1. Keep UI separate from model routing and build orchestration.
2. Use versioned JSON APIs under /api/v1; document request/response schemas before adding clients.
3. Keep user settings, conversations, project metadata, and model preferences in a platform-neutral schema.
4. Encrypt credentials at rest; never put provider keys, GitHub tokens, or signing keys in source code, URLs, logs, or generated ZIPs.
5. Android-only capabilities (MediaProjection, Android SpeechRecognizer, Android Keystore) must be exposed as optional device capabilities, not assumed by PC clients.
6. PC browser must use explicit sign-in and short-lived sessions; never collect a raw GitHub password. Prefer GitHub OAuth/App authorization with least-privilege repository permissions.
7. Sync must be opt-in, show what data is synced, support export/delete, and resolve conflicts by version/timestamp with user-visible choices.
8. APK artifacts must show build status, source commit, build log link, checksum, and expiry/retention details.
9. Build jobs must have resource/time limits, dependency pinning, artifact scanning, and cancellation.
10. Design responsive layouts for narrow phone, tablet, and wide desktop; keyboard navigation and accessible labels are required.

## Delivery stages
- Stage 1 (current): Android APK Builder Studio generates a starter project ZIP and includes a GitHub Actions workflow. It is not a one-tap hosted build service yet.
- Stage 2: validate generated ZIP and workflow in CI; test export on a physical Android phone.
- Stage 3: publish a responsive PC web companion with sign-in, project list, source editor/upload, build history, and APK artifact download.
- Stage 4: connect Android and PC clients to the same versioned backend and opt-in sync.
- Stage 5: optional desktop shell and optional local PC build integration.

## Release gates
Do not mark PC support complete until a desktop browser test matrix passes (Chrome/Edge/Firefox/Safari where supported), authentication and authorization are tested, keyboard/accessibility checks pass, and Android-to-PC sync has privacy and conflict tests. Do not promise background or unlimited builds; cloud provider quotas and costs apply.
