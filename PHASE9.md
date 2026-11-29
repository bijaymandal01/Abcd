# Phase 9 — Sequential Task Orchestration

Nova can conservatively recognize explicit multi-action commands separated by “then” or “and then”, plan supported actions, and run them sequentially through the capability registry.

Supported plan steps in this phase: launch an app, flashlight on/off, media volume up/down/mute, and battery status. Every segment must be understood and supported or the utterance falls back to the regular single-command parser. No partial plan is created from unsupported segments.

The execution result is reported after the task runner finishes or stops. This is scaffolding: it does not yet persist tasks, support resume, provide a step-by-step progress UI, or handle online tasks. Android app launches may switch the foreground app, so later steps are not guaranteed to have a visible foreground UI. Build/device testing has not been performed.
