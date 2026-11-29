# Phase 6 — Unified Voice-to-Capability Integration

This phase routes three existing voice-command types through registered capability executors:
- Flashlight on/off (`system.torch`)
- Media volume up/down/mute (`system.volume`)
- Battery status (`system.battery`)

The service now speaks the returned capability result instead of reporting a success message independently.

## Limits
- This is a partial migration. Alarm, timer, settings, calling, messaging, search and navigation still use their legacy paths.
- No APK build or device testing has been performed in this environment.
- The system capability implementations should be tested on actual Android devices; OEM restrictions may vary.
