# Lucky AI

Fresh Android-first Jarvis-style personal AI assistant.

## Milestones
- [x] Repository initialized
- [ ] Native Android shell and repeatable APK build
- [ ] Secure online model router
- [ ] Offline model runtime (after device capability check)
- [ ] Voice input/output
- [ ] Persistent memory and user-controlled backup
- [ ] Permission-gated Android actions
- [ ] Release signing and real-device testing

No fake model responses: disconnected engines must be reported as unavailable. API keys must never be committed to source control.


## Final Jarvis-style build scope

This branch combines the current Android assistant with permission-based one-shot screen capture and owner customization.

### Available in this source
- Online chat using configured OpenAI-compatible primary and optional fallback providers.
- Voice input and Hindi text-to-speech.
- Local notes and personal-memory controls.
- Conversation export/share and device diagnostics.
- Permission-gated screen capture initiated by the user and attached to the next chat request.
- Owner customization: assistant display name, reply language, response detail, personality/tone, and custom instructions.
- Encrypted provider credentials using Android Keystore.

### Planned modules — not yet implemented
- Offline model runtime and downloadable model catalogue (initial storage budget: 2 GB).
- Automatic online/offline routing with tested low-memory safeguards.
- In-app Upgrade Center, signed extension catalogue, update/rollback controls.
- Full appearance/theme/layout editor and named settings profiles.
- Backup/restore and expanded diagnostics.

### Device and release gates
The target phone has limited free RAM. Model selection must be based on real-device memory and speed benchmarks, not model-file size alone. Model downloads must be optional and user-approved. Screen capture and vision-provider compatibility require real-device tests. A successful CI build is not proof of runtime stability or installed-app upgrade compatibility.

Do not label planned modules as complete until implemented and tested on a physical Android device.

## Multi-device / PC direction
- The architecture is being kept platform-neutral so a future responsive PC browser companion can share projects, build history, and user-approved settings with Android.
- PC browser companion, shared cloud sync, and desktop packaging are planned—not currently shipped.
- See [Multi-device and PC architecture](docs/MULTI_DEVICE_PC_ARCHITECTURE.md) for API, security, sync, and release gates.
- Current APK Builder Studio is an Android screen that exports starter-project ZIPs; APK compilation is performed by GitHub Actions after the project is uploaded/authorized.
