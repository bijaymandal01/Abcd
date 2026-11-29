# Phase 8 — Communication workflow safety

This phase tightens the existing WhatsApp automation and status reporting.

- The Accessibility Service will only attempt to tap WhatsApp Send if it can find an editable composer containing the exact message draft Nova prepared.
- The matching draft check is performed at each retry, rather than tapping a Send control blindly.
- Nova's spoken result no longer claims the message was delivered or sent successfully. It says it attempted the action, but delivery cannot be verified.
- If Accessibility is unavailable, Nova opens the message draft and asks the user to tap Send.

This is not delivery verification: WhatsApp UI changes, accessibility tree exposure, and network state can prevent reliable confirmation. Test on a physical device.
