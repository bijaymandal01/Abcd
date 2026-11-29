# Nova Online Capabilities — Build 11

This build adds an explicit-consent online retrieval layer, while preserving offline phone-control commands.

## Implemented
- Internet permission and network-state permission in Android manifest.
- User confirmation before online retrieval: spoken/text Yes or No.
- DuckDuckGo HTML search result retrieval (up to five result snippets).
- Open-Meteo geocoding and forecast retrieval for a place query.
- Basic webpage text extraction for a URL.
- News requests are routed to a search for latest news about the requested topic.
- Exceptions/connection failures produce an honest failure response.
- Online network work is performed on a background thread.

## Commands to try
- `search for Kotlin coroutines` (consent first)
- `weather in Ranchi` (consent first; forecast currently reads first daily forecast in API data)
- `news about Android` (consent first)
- `read https://example.com` (consent first)

## Limitations
- Internet connectivity is not automatically toggled. Android restricts apps from silently enabling Wi-Fi/mobile data; Nova can ask and provide settings navigation in a future step.
- DuckDuckGo HTML markup can change; search parsing is best-effort and may return no extractable results.
- Page reader extracts plain text, not a true summary model; output is truncated.
- Weather currently returns first daily forecast from API response, not date-specific tomorrow selection. The command parser strips punctuation and URL commands may be affected; typed URL commands should be tested.
- No online result cache, offline model, network-quality detector, source credibility ranking, or user-facing browsing panel yet.
- No Android APK/device test or compilation verified in this package.
