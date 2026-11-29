# Phase 11 Online Code Audit

## Static/host checks performed
- `OnlineAssistant.kt` compiled independently with the installed Kotlin compiler. It succeeded (only Java URL deprecation warnings).
- `CommandParser.kt`, `NumberWords.kt`, and `Fuzzy.kt` compiled independently. They succeeded (one existing NumberWords warning).
- Weather parser regex was exercised on "weather in Ranchi tomorrow", "today", and no date; it correctly extracted the city/date qualifier.
- Reviewed service confirmation path, manifest permissions, and app permission dialog copy.

## Fixes made after review
- Fixed weather command parsing so "tomorrow" is retained as a separate mode, rather than silently fetching the first daily forecast (today).
- Forecast request now asks for two daily entries and selects today/tomorrow according to mode.
- Improved DuckDuckGo result extraction to account for snippets commonly being DIV elements, not only anchors.
- Added non-2xx HTTP handling, bounded response reads, and webpage script/style/noscript stripping.
- Corrected the Accessibility permission dialog's inaccurate claim that the app had no Internet permission.

## Bugs/limitations still present or not verified
- Full Android build could not be run: this project archive has no Gradle wrapper (`gradlew`), and this environment has no Android SDK installation/`android.jar` available.
- No physical-device testing, APK install, voice recognition testing, or live Internet endpoint testing was performed.
- DuckDuckGo HTML parsing is brittle and can change if the provider changes markup or blocks requests.
- Weather lookup currently reports high/low and condition only; it is a simple forecast and not a full weather answer. It does not support custom dates beyond the basic today/tomorrow selector.
- News mode uses ordinary search with a "latest news" query; it is not a dedicated news provider or guaranteed freshness.
- Webpage reader extracts and truncates text, it does not truly summarize, and pages with complex markup/anti-bot/cookies may fail or return poor text.
- URL validation is minimal (scheme only); no strict domain/redirect policy or browser-grade security is implemented.
- Online tasks are confirmation-gated at this voice flow, but there is no robust, persistent consent/audit system.
- This audit is not proof that the complete Android app compiles.
