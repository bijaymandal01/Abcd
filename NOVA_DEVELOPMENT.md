# Nova Development Baseline

Nova is being developed as a privacy-first, voice-driven Android task assistant. Its command execution architecture is progressively migrating from legacy action handlers into registered capability executors.

Phase 6 routes flashlight, media volume and battery commands through the capability registry. The migration is incomplete and not yet build-validated.

## Phase 9 — Sequential task orchestration
Added a conservative multi-action planner for explicit “then” command chains. Supported action types are app launch, flashlight, media volume, and battery status. Plans run sequentially through the capability registry and report the runner's final outcome. Unsupported chain segments cause fallback to single-command parsing. See PHASE9.md.
