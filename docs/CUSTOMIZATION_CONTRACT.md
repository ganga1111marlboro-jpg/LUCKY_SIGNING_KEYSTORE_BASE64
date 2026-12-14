# Lucky AI — Owner Customization Contract

## Product rule
Every supported capability must be configurable by the owner from the app. Defaults should be useful, settings should persist locally, and every setting must have a documented reset path. A setting must never claim to work unless the relevant runtime capability exists.

## User-facing control groups
- Assistant identity: display name, personality preset, response tone, language and response detail.
- Appearance: dark/light/system theme, accent colour, text size, chat density, wallpaper and motion.
- AI behaviour: online/offline preference, primary/fallback order, model choice, temperature where supported, context/history limits and transparent usage limits.
- Offline models: catalogue, compatibility, download budget (initially 2 GB), download/pause/resume, active model, remove and verify.
- Features: independently enable/disable voice, screen understanding, documents, research, notes/memory and future modules.
- Privacy: memory categories, retention, export/delete, network permissions and provider data disclosure.
- Device integration: permission status, per-feature permission prompts and explicit confirmation for sensitive actions.
- Maintenance: diagnostics, backup/restore, update channel, changelog, rollback and reset.

## Profiles
Allow owner-created profiles such as Personal, Work, Travel and Jarvis. Profiles are named snapshots of supported settings. Switching profiles must not silently change Android permissions, API keys, or delete data.

## Extension manifest
Each add-on must declare:
- stable ID, name, version and description;
- module type (feature or model);
- minimum app version and supported Android/API/ABI/runtime;
- required Android permissions and why they are needed;
- download size, installed size and minimum recommended free RAM;
- cryptographic checksum, publisher/signature and licence/source;
- settings schema, default values and migration/reset behaviour;
- rollback compatibility.

Reject unsigned, checksum-invalid, incompatible or unknown-permission packages. Never execute arbitrary downloaded code as a plugin. Prefer built-in, reviewed feature modules and model files loaded by a known runtime.

## Safety and reliability
- User approval is required before downloads, updates, permission grants, screen capture or device actions.
- Do not install APK updates silently; Android's package installer remains in control.
- A failed module must not crash chat or unrelated modules.
- Keep settings and user data separate from model cache; cleanup must never delete user data.
- Do not export API keys in plaintext. Keep provider secrets in Android Keystore.
- Report unavailable features honestly; never substitute fabricated AI output.
- Keep a visible restore-defaults action and an exportable settings backup.

## Delivery gates
A control is marked complete only after its setting persists across app restarts, changes the actual runtime behaviour, handles invalid values, and has been tested on a real Android device. UI-only toggles that do not affect behaviour are not considered complete.
