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
  kept open on the folder), 1 s debounce, no refresh indicator. No polling and no service for it
  (the only background work is that of *Automatic deletion*); manual refresh and reload on resume
  remain.
- List item layout: each recording is an `OutlinedCard` with 16 dp side margins, 8 dp apart, no
  dividers between them; the highlight of the loaded one and the selection are the card's container
  colour. Line 1 name (or number if no contact) in bold, in the accent (primary) colour in the card
  loaded in the player, + photo on the right; line 2 incoming/outgoing arrow **left of the number**
  (on line 1 when there is no contact); the number below has the same text style as the name but is
  neither bold nor accented; then the comment, if any (see *Comments*), 12 dp below the number;
  line 3 "time · duration" after a clock icon (same size as the arrow), 12 dp below the comment or
  else the number, the duration **with unit symbols** ("4 min 3 s", zero units omitted; full words
  only for screen readers), with the "New" pill at its right end when new (see *New recordings*);
  line 4, only while the action bar is shown, "file type · size" after a file icon
  (extension in upper case, locale-aware size; what is unknown is left out); action bar,
  under a horizontal divider that shows and hides with it, hidden by default (play/pause, call, all
  the recordings of the contact or number, favorite, comment, share, delete, icon only, aligned
  right, wrapping when they do not fit; no 3-dot menu). Call: `CALL_PHONE` is requested on tap
  (granted: direct call; denied: dialer); no icon without voice telephony; the permission also has
  its card in Settings, but no notice in the list. The button for all the recordings opens the
  caller as the view by contact does (not shown inside an open caller). Tapping the card shows or
  hides the bar, never starts playback; one card open at a time; it stays open after an action and
  across reloads, searches and rotation (not persisted). PLAY exists only in the bar. No photo or
  no permission: no photo and no placeholder.
- Favorites: a star toggle in the action bar (filled, accent colour when on); recordings are not
  favorites by default. A favorite also shows a filled accent star at the right end of the time
  line, folded or open, and nothing otherwise; tapping it removes the favorite (not a button while
  selecting: the tap selects). It takes only the icon's size, with a 48 dp touch target. Stored
  by file name (`FavoritesRepository`, DataStore), so they survive picking the folder again; only
  deleting from the app removes one, not a file missing from the folder: no automatic purge of
  favorites (the user decided so). A top-bar star shows only the favorites, also inside an open caller and in the
  view by contact (callers with some favorite; count and latest date of the favorites); it is off
  each time the app opens (never persisted). It combines with the search; an open caller without
  favorites stays open. Empty state "No favorites".
- Comments: one free text per recording, always visible on its card between the number and the time
  line, 12 dp from each, after a comment icon beside its first line; at most 3 lines while the card
  is folded, all of it while open; nothing (no gap) without one. A button of the action bar, between
  favorite and share, opens a dialog to write it, with Save, Cancel and, only when there is a stored
  one, Delete (no second confirmation); back closes it, tapping outside does not. Trimmed; saving it
  blank removes it. Stored by file name (`CommentsRepository`, DataStore, one entry per comment);
  removed only when the recording is deleted from the app: no automatic purge, as with favorites.
  The search looks into them.
- New recordings: new = the file's modification time (else the start time of its name, in the
  system zone) is strictly later than the moment the app was last left. Leaving = the activity
  stops other than for a configuration change: any exit counts, also calling, sharing to another
  app or turning the screen off; rotating and visiting the app's Settings screen do not. Marks
  last until the app is left and entered again (no grace period) and also reach recordings that
  arrive while it is open. First run (nothing stored): counted from that opening. Stored by
  `LastAccessRepository` (DataStore). A recording shows a "New" pill on its time line, before the
  favorite star; a caller's count reads "5 recordings · 2 new", counting what it shows. Nothing in
  the player.
- Automatic deletion: optional, off by default (*Settings → Automatic deletion*); days from 1 to
  9999, the dialog proposes 90. Deletions cannot be undone: in doubt, nothing is deleted.
  Favorites and commented recordings are never deleted automatically, nor the one loaded in the
  player or whose comment is being edited (`RecordingsInUse`). Age = the later of the start time in
  the name (current zone) and the file's modification time; old = strictly more than days × 24 h.
  Only `audio/*` files of the folder whose name parses. Protected names are read in one go, and if
  they cannot be read nothing is deleted (never treated as "none"). Before each deletion the
  settings, the protected names and what is in use are read again; oldest first, one at a time,
  through `DeleteRecordingUseCase`; `NO_PERMISSION` or `NOT_ALLOWED` stops. Changing the folder or
  the file-name format turns it off (what would be deleted is no longer what was confirmed).
  Turning it on or changing the days goes through a dialog that shows how many would be deleted
  now; turning it off is immediate. Runs on entering the app (creation and resume of the
  recordings screen, never delaying the list) and once a day in the background with the
  framework's `JobScheduler` (persisted periodic job, only while on; no notification), chosen over
  WorkManager because it adds no dependency nor permissions such as `ACCESS_NETWORK_STATE`; it
  needs `RECEIVE_BOOT_COMPLETED` to survive restarts. On entering, one snackbar tells how many
  were deleted automatically since the last access, all runs added up; the count is stored and
  discounted once shown, and another message is not replaced by it. Its section in Settings goes
  right below the folder. Switches in Settings are at the top right of their card, not centred.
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
  are ordered by their latest recording. A caller's card is an `OutlinedCard` with the same
  margins and highlight as the recordings; it shows name, numbers, recordings count (with the new
  ones, see *New recordings*) and latest date, one per line; the name (or number if no
  contact) is bold, in the accent colour when the card is highlighted by the player; the numbers
  below have the same text style but are neither, with 12 dp between them and the count; the
  photo is at the top right, as in the recordings list. A
  top-bar icon switches views and stores the choice in the setting *Initial view* (default: all
  recordings), which applies when the app opens, so it opens in the last view chosen. Search is
  hidden for an open caller. A caller can also be opened from a recording card of the full list:
  the view and the setting do not change, and closing it (✕ or back arrow, system back) returns to
  the list it was opened from, with its search.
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
  grant button. `CALL_PHONE` has its card there (only on devices that can call) but no notice in the
  list (`AppPermission.enrichesRecordings`).
- Player: panel fixed at the bottom; ✕ closes; PLAY on another item switches. On top: contact photo
  at the top left (only if there is one, no placeholder), name or number in bold (no accent colour
  here), number on a second line (only with a contact name; same style as the name, not bold), date
  and duration on the last line after the same clock icon as the card, and play/pause at the top
  right, left of ✕. The seek bar is alone at the bottom edge of the panel. An error hides
  play/pause and replaces the seek bar. Contacts and durations that arrive later reach the panel
  too. The card loaded in the player is highlighted in the list (also while paused). Thin 4 dp seek
  bar with a small round thumb; no times are shown on it, position and total are only announced to
  screen readers. Foreground-only playback: pauses when the app goes to the background (not on
  rotation) and keeps the position.
- System back on the recordings screen undoes one thing per press: multiple selection, player panel
  (as its ✕), open action bar (only if its card is listed), open caller; then it leaves the app.
- Search: always-visible field above the list; name = substring ignoring case, accents and extra
  spaces; number = digits-only substring ignoring separators, with no special country-prefix
  handling; comment = same rule as the name, and comments only take part in the filtering while a
  search is active; only days with matches are shown and headers count only matches; "No results"
  state; the query is not persisted.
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
