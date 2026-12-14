# Lucky AI Upgrade Center — Architecture

## Product goal
Lucky AI must be extensible by its owner from inside the Android app. Adding a compatible model or feature should not require editing the chat screen or replacing the whole application.

## Core design
- **Core shell:** chat, navigation, permissions, settings, diagnostics, update handling.
- **Feature modules:** voice, screen understanding, documents, research, notes/memory and future tools. Each module declares an ID, display name, version, required permissions, storage estimate, compatibility range and enabled state.
- **Model manager:** provider/model catalog, downloadable model metadata, checksums, license/source, size, supported runtime/ABI, context limit and minimum RAM recommendation. Never ship a multi-GB model inside the base APK.
- **AI router:** online primary -> configured secondary -> local model when available. Clearly label which engine answered; never fabricate an answer when all engines fail.
- **Upgrade center:** signed/verified catalog, compatibility checks, download progress, checksum verification, install/rollback and changelog. Updates must be opt-in; no silent APK install.
- **Storage manager:** user-set model budget (initial target 2 GB), free-space preflight, resumable download, safe cleanup of unused model files. Do not delete chat/memory/backups to make room.
- **Backup & restore:** export/import user-owned settings, notes and memory with encryption option. API keys remain protected by Android Keystore and are excluded from plain exports by default.
- **Permissions & safety:** request Android permissions only when a feature is enabled and used; explain why; allow revoke/disable. Screen capture and device actions require explicit user confirmation.
- **Diagnostics:** show device RAM/storage, model memory estimate, last error, active engine and test results. Distinguish build success from real-device runtime verification.

## Model policy for the initial device profile
The current reported device profile is about 5.3 GB total RAM, 1.2 GB available RAM and 7.7 GB free storage. The first model download budget is 2 GB. These are not equivalent: a model file that fits in 2 GB may still exceed available runtime RAM. Start with an optional small quantized model candidate and benchmark cold start, peak memory, response latency, Hindi quality and thermal stability before recommending it. Never promise a larger model will run smoothly without device testing.

## Extension contract
Each feature/model must be independently versioned and described in a machine-readable manifest. The app should reject unknown permissions, invalid checksums, unsupported runtimes and incompatible versions. A module failure must not crash chat or disable unrelated modules.

## Release gates
1. Unit/build checks pass.
2. APK package ID, signing identity and version are checked against the installed app before upgrade.
3. Model download, checksum, pause/resume, delete and reinstall are tested.
4. Online failure -> secondary -> offline routing is tested with airplane mode.
5. Screen/voice/document features are tested on the actual phone with permissions granted and denied.
6. Backup/restore and rollback are tested.
7. Only then call the release ready. A successful CI build alone is not proof of phone compatibility.

## Current known gaps
- The existing Android project is a single-activity Kotlin app; it needs refactoring into core services and feature modules.
- The existing build does not include an offline model/runtime.
- The screen-assistant work is in a separate pull request and is not yet verified on the phone.
- Do not merge experimental features or replace the installed APK until package/signing compatibility is confirmed.
