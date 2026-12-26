# AGENTS.md

Guidance for AI coding agents working on this repository. Read [README.md](README.md) for what
the app does and how it is built, and [PLAN.md](PLAN.md) (Spanish) for the original requirements.
This file covers how to work here: rules, commands, conventions and decisions already taken.

## Project in one paragraph

Native Android app (Kotlin, Jetpack Compose, Material 3, MVVM, Coroutines/Flow, Hilt, DataStore,
Navigation Compose, Media3) that lists, plays, shares and deletes call recordings made by an
**external** recorder app. It never records audio. Recordings are read through the Storage Access
Framework from a user-picked folder; file names are parsed with a configurable regex; contacts
(PhoneLookup) and the call log are optional enrichments.

## Working rules (from PLAN.md §18–19, mandatory)

- **No git operations that change history or remotes**: no commits, no branches, no push, no
  releases, no destructive repository operations. Leave all changes uncommitted.
- **Do not take functional decisions on your own.** Do not add features that were not requested,
  and do not remove or change requirements without authorization.
- **On any ambiguity, stop**: explain it, present alternatives with pros and cons, recommend one,
  and wait for the user's answer. A proposal is not approved just because it was presented.
- Do not introduce relevant dependencies or technologies without justifying the need, and do not
  change the agreed architecture without asking first.
- Do not modify files outside the project's scope without authorization. Do not edit `PLAN.md`.
- Work incrementally, keep the project compiling, run the tests, and report the files created and
  modified at the end of each task.
- Whenever a Gradle file changes (`*.gradle.kts`, `gradle/libs.versions.toml`,
  `gradle.properties`), remind the user to **sync the project in Android Studio**.
- The user writes in Spanish; reply in Spanish unless asked otherwise.

## Commands

The environment is Windows. Gradle needs the JDK bundled with Android Studio:

```bash
# Git Bash
export JAVA_HOME="/c/Program Files/Android/Android Studio/jbr"
./gradlew assembleDebug testDebugUnitTest lintDebug --console=plain -q
./gradlew connectedDebugAndroidTest   # needs a device or emulator; see the warning below
```

```powershell
# PowerShell
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
.\gradlew.bat assembleDebug testDebugUnitTest lintDebug
```

- Count test results from `app/build/test-results/testDebugUnitTest/*.xml` (and
  `app/build/outputs/androidTest-results/connected/debug/*.xml` for instrumented tests).
- Lint is expected to report only `NewerVersionAvailable` (Kotlin is pinned on purpose). Any other
  lint finding is new and must be fixed or justified.
- `adb` is at `$LOCALAPPDATA/Android/Sdk/platform-tools/adb.exe`. In Git Bash, prefix adb calls
  with `MSYS_NO_PATHCONV=1` so device paths such as `/sdcard/...` are not rewritten.
- Start the app with the launcher intent
  (`am start -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n com.ryosoftware.call_recordings_manager/.MainActivity`);
  a plain `am start -n` stacks extra activity instances.
- Python is not installed. Use the dedicated edit tools, or `perl` for scripted edits.

**Warning:** `connectedDebugAndroidTest` uninstalls the app when it finishes, erasing the folder
grant, settings and runtime permissions on the device. After running it, reinstall and re-grant
the folder through the system picker (*Settings → Recordings folder → Select folder*), and grant
the permissions again (`pm grant com.ryosoftware.call_recordings_manager android.permission.READ_CONTACTS` /
`READ_CALL_LOG`). Mention this to the user.

## Versions and build quirks

- AGP 9.5 with built-in Kotlin, Gradle 9.9, KSP. **Kotlin is pinned to 2.4.21** because of
  Hilt 2.61; do not upgrade it without checking Hilt compatibility.
- `compileSdk` is 37.1 (`release(37) { minorApiLevel = 1 }`), required by the Compose BOM.
  `minSdk` 26, `targetSdk` 37.
- Material 3 is 1.5: a `Slider` with custom `thumb`/`track` slots needs the `SliderState`
  overload (`SliderState(value, steps, range)` positional), not the `value =` overload.
- Release builds use R8 (`isMinifyEnabled = true`); they have been verified to work. No release
  signing key is configured.

## Architecture and conventions

- Layers: `domain` (plain Kotlin, no Android imports, JVM-testable), `data` (Android
  implementations of the domain repository interfaces), `presentation` (Compose + ViewModels),
  `player` (`AudioPlayer` interface, Media3 implementation), `di` (Hilt modules).
- New business logic goes into `domain` with unit tests. Android APIs stay behind repository
  interfaces in `data`.
- ViewModels expose `StateFlow` built with `stateIn(viewModelScope, WhileSubscribed(5_000), …)`.
  Heavy work (grouping, filtering, parsing) runs on the injected `@DefaultDispatcher`, never on
  the main thread.
- Text fields bound to a ViewModel keep their text as Compose state (`mutableStateOf`) updated
  synchronously, and feed a separate `MutableStateFlow` for derived work. Driving a `TextField`
  from a collected flow loses keystrokes.
- `ObserveRecordingsUseCase` emits the list as soon as files are parsed and matched with the call
  log, then progressively adds contacts (batches of 20, newest first) and durations (batches of 16).
  Keep that responsiveness when changing it.
- Strings: every user-visible text goes in **both** `res/values/strings.xml` (English, default)
  and `res/values-es/strings.xml` (Spanish). Untranslatable texts get `translatable="false"` and
  live only in `values/`. Never hard-code user-visible text in Kotlin.
- Accessibility: list items expose one merged `contentDescription`; decorative icons use
  `contentDescription = null`; texts already announced elsewhere use `clearAndSetSemantics {}`.
  Check new UI with dark mode and a large font scale.
- Comments and KDoc are in English and explain *why*, not *what*.

## Tests

- Unit tests (`app/src/test`) use JUnit 4, Turbine and kotlinx-coroutines-test, with
  `MainDispatcherRule` (UnconfinedTestDispatcher). Fakes live in
  `com.ryosoftware.call_recordings_manager.testing` (`FakeContactRepository`,
  `FakeAudioPlayer`, `FakeRecordingFileRepository`, …). A `StateFlow` built with `WhileSubscribed`
  only runs while collected, so collect it (e.g. with Turbine) in tests.
- Instrumented tests (`app/src/androidTest`) cover Media3 playback, duration reading, SAF
  safeguards and Compose components. UI tests that assert literal texts wrap content in
  `WithLocale(...)` (`testing/WithLocale.kt`) so they pass in any device language.
  `SafRecordingFileRepositoryTest` uses a directory the app is never granted, so device state does
  not affect it.
- Add or update tests with every change; run unit tests and lint before reporting.

## Decisions already approved by the user

Do not reopen these. Ask before changing any of them.

- Package/applicationId `com.ryosoftware.call_recordings_manager`; not distributed on Google Play; `READ_CALL_LOG`
  requested at runtime.
- File names: extension stripped before applying the regex; only `audio/*` MIME types; files that
  do not parse are hidden silently. The recorder writes `.m4a`.
- Phone matching (call log): libphonenumber, region SIM → network → locale; `EXACT_MATCH` and
  `NSN_MATCH` accepted, `SHORT_NSN_MATCH` rejected; unparseable numbers match only on identical
  digits.
- Call matching: second precision; window = call start … max(nominal end, min(nominal end + 60 s,
  next INCOMING/OUTGOING call start, exclusive)); zero-duration calls never match; only
  INCOMING/OUTGOING calls; DST overlap tries both offsets; ambiguous recordings are shown without
  call data. Never hide a valid recording.
- Contacts: system `PhoneLookup` with an in-memory cache invalidated by a `ContentObserver`.
- Durations: JSON cache, progressive loading.
- Automatic reload: only while the list screen is visible, from SAF change notifications (cursor
  kept open on the folder), 1 s debounce, no refresh indicator. No polling and no service; manual
  refresh and reload on resume remain.
- List item layout: line 1 name (or number if no contact) + photo on the right; line 2
  incoming/outgoing arrow **left of the number** (on line 1 when there is no contact); the number
  has the same text style as the name; line 3 time, 12 dp below the number; line 4 duration **in
  words** ("4 minutos y 3 segundos", zero units omitted); action bar hidden by default
  (play/pause, call, share, delete, icon only, aligned right; no 3-dot menu). Call: `CALL_PHONE`
  is requested on tap (granted: direct call; denied: dialer); no icon without voice telephony; the
  permission is not part of `AppPermission` or Settings. Tapping the card shows or hides it, never
  starts playback; one card open at a time; it stays open after an action and across reloads,
  searches and rotation (not persisted). PLAY exists only in the bar. No photo or no permission:
  no photo and no placeholder.
- Multiple selection: a long press on a card enters it (folding any open bar); tap or long press
  toggles; no action bar and no playback from cards; unselecting the last one, ✕ or system back
  leaves it. Top bar: ✕, "N selected" and delete (the only action for now) instead of refresh and
  settings. Search field disabled meanwhile; the player keeps working. Survives rotation, not
  persisted; recordings that disappear on reload are unselected. Delete confirms the number of
  files (one recording: the detailed text); cancelling keeps the selection.
- Views: all recordings, or by contact (a list of callers; tapping one shows all its recordings,
  with everything the full list offers). One screen, one ViewModel and one load: no navigation
  destination, so switching never reloads or cuts playback. Grouping by contact (`lookupKey`) when
  contacts can be read; by equivalent numbers otherwise and for numbers without contact. Callers
  are ordered by their latest recording. A caller's card shows name, numbers, recordings count and
  latest date, one per line; the numbers have the same text style as the name, with 12 dp between
  them and the count. A top-bar icon switches views. The setting *Initial view* (default: all
  recordings) applies when the app opens. Search is hidden for an open caller.
- List fast scroller: draggable thumb on the right edge, only while the list scrolls (hides 1.5 s
  later); date bubble (as in the day headers) only while dragging; position measured in items, not
  pixels; not shown for lists under about 3 screens; ignored by screen readers; own component,
  no dependencies.
- Haptics: a ContextClick through the system's touch feedback; no `VIBRATE` permission. Every
  button and the recording card; a tick when the day changes while dragging the fast scroller; on
  the seek bar, only for changes made by the user (first change of a gesture, then each new step of
  max(1 s, duration / 20)); none on scrolling. Setting `hapticFeedback` (*Settings → Vibration*),
  on by default, governs all of them through `LocalHapticsEnabled`. `withHaptic` and
  `rememberTick` (`presentation/common`) are the only way to give haptics (the one exception is the
  sample tick of that switch when turned on). New buttons must use `withHaptic`.
- Dates (list headers, delete dialog): the locale's MEDIUM date, without the year when it is the
  current one, prefixed with Today/Yesterday when it applies ("Ayer, 25 dic").
- Permission notices can be hidden persistently; *Settings → Permissions* shows each status with a
  grant button.
- Player: panel fixed at the bottom; ✕ closes; PLAY on another item switches. Controls only, in one
  row: play/pause, seek bar, ✕; no name, date or photo. The card loaded in the player is highlighted
  in the list (also while paused). Thin 4 dp seek bar with a small round thumb, position under its
  left end and total under its right end. Foreground-only playback: pauses when the app goes to the
  background (not on rotation) and keeps the position.
- Search: always-visible field above the list; name = substring ignoring case, accents and extra
  spaces; number = digits-only substring ignoring separators, with no special country-prefix
  handling; only days with matches are shown and headers count only matches; "No results" state;
  the query is not persisted.
- File-name format: the user removed the template mode; Settings shows three fields, always visible
  (regex, date format, time format), which are the only source of truth for parsing. Below them, an
  example file name with `.m4a` is generated from the regex and checked with the parser, or the
  pattern is reported as having errors. Extensions are never part of the regex. Settings has no
  pattern test field (removed by the user; this overrides PLAN.md §10).
- Languages: English is the default (`values/`), Spanish in `values-es/`.

## Still to verify on a real device

Contact photos (the emulator has none), PhoneLookup and number matching with a Spanish SIM, real
`.m4a` files from the recorder, the 60 s tolerance against a real call log, and the automatic
reload when the recorder writes a file (whether the storage provider notifies it). The emulator used
so far is in the US region, so PhoneLookup there does not match Spanish numbers saved with `+34`.
