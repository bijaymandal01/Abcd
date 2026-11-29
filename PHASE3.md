# Nova Phase 3 — First Android capability

Added an Android app-launch capability and a factory for the initial capability registry.

## New files
- `core/AppLaunchCapability.kt`: accepts an app name, fuzzy-matches installed launcher apps, rejects weak/ambiguous matches, and launches a matched app.
- `core/AndroidCapabilityFactory.kt`: registers the app-launch capability in a central registry.

## Invocation data
The capability accepts an argument map containing `app`, e.g. `{"app":"WhatsApp"}`.

## Limitations
- This is a capability implementation and registry factory, not yet wired into the voice service/task planner UI.
- Matching is heuristic; user-facing disambiguation UI is not yet implemented.
- Android package visibility and OEM behavior may vary.
- No build verification was performed in this environment.
