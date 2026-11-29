# Phase 7 — Contact Resolution

Implemented a local contact matching helper and improved clarification flow.

- Ranks local contact matches using the existing fuzzy score.
- Keeps distinct name/number entries rather than collapsing contacts solely by name.
- Offers up to five candidate contacts when a match is ambiguous.
- Accepts candidate selection by spoken full name or ordinal (first/second/third/fourth/fifth).
- Requires confirmation before the existing call/message action proceeds.
- Uses existing Contacts permission; no network/API is introduced.

This phase has not been compiled or device-tested. Contact access still depends on the app having READ_CONTACTS permission granted at runtime. The spoken selection dialogue is limited to the service's existing single-turn voice capture behavior.
