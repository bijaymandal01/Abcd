# Phase 4 — Voice-to-Capability Integration

The existing voice command flow now routes resolved app-launch requests through the new capability registry (`app.launch`) instead of directly invoking the legacy package-launch helper.

- The existing parser and ambiguity prompts are preserved.
- App launching uses the registered capability executor.
- A fallback legacy launch path remains if the capability is unavailable.
- This is a limited integration: other commands still use the existing Actions/command path.

Build validation has not been performed in this environment. Android Studio/Gradle wrapper files are not included in the recovered archive.
