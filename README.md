# Call recordings manager

**English** · [Español](README.es.md)

Native Android app to browse, play, share and delete the call recordings made by an external
recorder app. **The app does not record calls**: it only manages audio files that already exist.

- List grouped by day, newest first.
- A second view by contact or number: the callers with recordings, and all those of the one tapped.
- For each recording: time, number, contact name and photo, duration ("4 min 3 s"), and call type
  (incoming/outgoing) when the recording can be reliably matched with the call log.
- Always-visible search field above the list, by contact name, number or comment.
- Playback in a panel fixed at the bottom, sharing (`ACTION_SEND`) and deletion with confirmation.
- Multiple selection with a long press, to delete several recordings at once.
- Favorite recordings, marked with a star, and a top-bar filter that shows only them.
- A comment on any recording, shown on its card.
- A mark on the recordings added since the app was last used.
- Optional automatic deletion of old recordings, sparing favorites and commented ones.
- Settings: directory (Storage Access Framework), file-name format (regular expression and date and
  time formats, with an example file name), permission status, initial view, vibration on touch
  and automatic deletion.
- System theme (light/dark) with dynamic color (Android 12+).
- User interface in English (default) and Spanish.

## Technologies

Kotlin, Jetpack Compose, Material 3, MVVM, Coroutines/Flow, Hilt, DataStore, Navigation Compose,
Media3 (ExoPlayer), Coil 3 (contact photos), libphonenumber (number comparison) and
kotlinx.serialization (duration cache). Tests use JUnit 4, Turbine, kotlinx-coroutines-test and
Compose UI Test.

Build versions: AGP 9.5 (built-in Kotlin), Gradle 9.9, Kotlin 2.4.21 (pinned for compatibility
with Hilt 2.61) and KSP. All versions live in [gradle/libs.versions.toml](gradle/libs.versions.toml).

## Android compatibility

| Setting       | Value                                       |
|---------------|---------------------------------------------|
| `minSdk`      | 26 (Android 8.0)                            |
| `targetSdk`   | 37                                          |
| `compileSdk`  | 37.2 (required by the Compose BOM)          |
| applicationId | `com.ryosoftware.call_recordings_manager`   |

Compatibility notes:

- Dynamic color only exists on Android 12 (API 31) and later. Older versions use the app's static
  palette.
- Named regex groups are read with `java.util.regex.Matcher.group(String)`, available since
  API 26.
- File access always goes through SAF, so it does not depend on each version's storage changes
  (scoped storage).

## Languages

The user interface is available in English and Spanish:

- [app/src/main/res/values/strings.xml](app/src/main/res/values/strings.xml): English texts. This
  is the default language, used for any system language other than Spanish.
- [app/src/main/res/values-es/strings.xml](app/src/main/res/values-es/strings.xml): Spanish texts,
  used when the system language is Spanish (any country).

A new text must be added to both files; lint reports a missing translation
(`MissingTranslation`). Texts that are not translated are marked `translatable="false"` and live
only in `values/`. Dates and times are formatted with the system language and region.

## Architecture and project layout

MVVM with separate layers. The domain is plain Kotlin (no Android dependencies) and is covered by
JVM unit tests.

```
app/src/main/java/com/ryosoftware/call_recordings_manager/
├── domain/                 Business logic, no Android
│   ├── model/              Models (Recording, PhoneCall, ContactInfo, FileNamePatternConfig, …)
│   ├── parser/             Pattern validation and file-name parsing
│   ├── matching/           Recording ↔ call matching and phone-number comparison
│   ├── grouping/           Grouping by day and by caller
│   ├── search/             Search by name, number or comment
│   ├── repository/         Interfaces implemented by the data layer
│   └── usecase/            Use cases (observe recordings, delete, save pattern, …)
├── data/                   Implementations on Android APIs
│   ├── storage/            SAF, duration reading and its JSON cache
│   ├── settings/           Settings in DataStore
│   ├── contacts/           Contact lookup (PhoneLookup) with a cache
│   ├── phone/              Call log and device region
│   ├── permission/         Runtime permission status
│   └── background/         Daily job of the automatic deletion (JobScheduler)
├── player/                 Player (AudioPlayer interface and Media3 implementation)
├── presentation/           Compose: screens, ViewModels, navigation and theme
│   ├── recordings/         List, player panel, dialogs
│   ├── settings/           Settings, permissions
│   ├── common/             Shared helpers (permissions, sharing, calling, formatting)
│   ├── navigation/
│   └── theme/
└── di/                     Hilt modules
```

List data flow: `ObserveRecordingsUseCase` combines the settings with the directory contents and
produces a `Flow`. For each load it:

1. Lists the `audio/*` files in the directory.
2. Parses the names with the configured pattern.
3. Matches the recordings with the call log, if permitted (a single query).
4. Shows the list right away, with the durations already cached and the contacts already looked
   up before.
5. Fills in, concurrently and progressively:
   - the missing contacts, if permitted, in batches of 20 numbers, newest recordings first;
   - the missing durations, in batches of 16 files.

`RecordingsViewModel` exposes it to the UI as a `StateFlow`, filtered by the current search.

The list is reloaded when the screen is resumed, with the refresh button or pull-to-refresh, and,
while the screen is visible, when the recordings folder changes (the last one without a progress
indicator, once the changes have been quiet for a second). That automatic reload relies on the
notifications of the storage provider, which some providers may not send; the manual refresh and
the reload on returning to the app always remain. A recording still in progress may appear before
its duration can be read.

## Main screen

Each recording in the list looks like this:

```
Contact name                           Photo
↙ Number
💬 Comment                                      (only if there is one)
🕒 Time · duration                   New   ★    ("New" if new, ★ on favorites)
📄 File type · size                             (only after tapping the card)
─────────────────────────────────────────────   (divider and bar only after tapping the card)
    ▶   Call   Contact   ☆   💬   Share   Delete
```

- Without a contact, the number takes the first line and is not repeated.
- The photo only appears if the contact has one and the contacts permission is granted; there is
  no placeholder.
- The arrow shows an incoming (↙) or outgoing (↗) call. It only appears when the recording has been
  reliably matched with a call-log entry.
- The duration is written with unit symbols, leaving out units that are zero: "3 s", "4 min 3 s",
  "2 h 3 s" (screen readers say it in full words). While it is being read, "…" is shown, and "—"
  if it cannot be read.
- While a card is open it also shows the file type (its extension, e.g. "M4A") and size.
- Tapping a card shows or hides its action bar, separated by a horizontal line: ▶ (pause while
  playing), call, all the recordings of that contact or number, favorite, comment, share and delete
  (with confirmation), aligned to the right (on narrow screens they wrap to a second line). Only one card
  shows it at a time, and it stays open after using an action. Playback only starts from the ▶ of
  the bar; tapping the card never plays.
- The call icon only appears on devices that can make voice calls.
- A long press on a card starts multiple selection: cards show a checkbox, a tap selects or
  unselects them, and the top bar shows the number selected, ✕ and delete (with a confirmation
  stating how many files will be deleted) instead of refresh and settings. ✕, back or unselecting
  the last one leaves it. The search field is disabled meanwhile, so that no selected recording is
  hidden.
- System back undoes one thing per press, in this order: leaves multiple selection, closes the
  player, hides the open action bar, returns from a caller to the list it was opened from. With
  none of these, it leaves the app.
- Dates (day headers and delete confirmation) use the medium format of the system, without the year
  when it is the current one, and are prefixed with "Today" or "Yesterday" when they are
  ("Yesterday, Dec 25").
- While the list scrolls, a thumb appears at the right edge and goes away shortly after it stops.
  Dragging it scrolls fast, with a bubble showing the date of the day the list is at. It is not
  shown for lists shorter than about three screens.
- Buttons and cards give a light haptic tick, and so does dragging that thumb each time the list
  reaches another day, and moving the player's seek bar (about 20 ticks along it, at most one per
  second of audio). It is on by default and can be turned off in Settings; it also follows the
  system's touch feedback setting and needs no permission.

The player is a panel fixed at the bottom while a recording is loaded:

```
 Photo  Name (or number)                   ⏸  ✕
        Number (only with a contact name)
        🕒 Date · duration
 ━━━━━━━━━━━━━━●──────────────────────────────
```

- It says which recording is loaded: contact photo (if there is one), name or number, the number
  again below the name, and date and duration. The card of that recording is also highlighted in
  the list while the panel is open, also when playback is paused.
- Pressing ▶ on another recording switches to it; ✕ closes the panel.
- The position bar can be dragged or tapped. It shows no times; screen readers announce the
  position and the total.
- When the app goes to the background, playback pauses and keeps its position. Rotating the screen
  does not pause it.
- Errors (missing file, no permission, unsupported format) hide play/pause and replace the position
  bar with a message.
  The no-permission one also has a button that opens *Settings*, to select the folder again.

### Favorites

- The star in the action bar of a recording marks or unmarks it as a favorite. Recordings are not
  favorites by default.
- A favorite also shows a star at the end of its time line, whether the card is open or not; tapping
  it removes the favorite (during multiple selection it just selects the card).
- The star in the top bar shows only the favorites, combined with the search. In the view by contact
  it lists the callers with some favorite, counting only those, and an open caller shows only its
  favorites. It is always off when the app opens.
- Favorites are remembered by file name, so they survive selecting the folder again. Deleting a
  recording from the app removes its favorite.

### Comments

- The comment button in the action bar of a recording opens a dialog to write or change its comment,
  or delete it. Back closes it without saving; tapping outside does not close it.
- The comment is always shown on the card, between the number and the time: up to three lines while
  the card is closed, all of it while open.
- Like favorites, comments are remembered by file name, so they survive selecting the folder again.
  Deleting a recording from the app removes its comment.

### New recordings

- A recording is new when its file was written after you last left the app (if the storage does not
  give that time, the one in the file name is used). Its card shows a "New" label on the time line,
  and in the view by contact the count of each caller says how many are new.
- The marks stay until you leave the app and enter it again. Recordings that arrive while it is open
  are marked too.
- Any exit counts, also calling, sharing to another app or turning the screen off. Rotating the
  screen or visiting the app's settings does not.
- The first time the app is used, nothing already there is marked.

### Automatic deletion

Off by default. When turned on in *Settings → Automatic deletion*, recordings older than the number
of days chosen (1 to 9999; 90 is proposed) are **deleted from the device, with no way to undo it**.

- Before turning it on, or changing the days, a dialog says how many recordings would be deleted
  right then. Turning it off takes effect at once.
- Favorites and recordings with a comment are never deleted automatically, nor is the one in the
  player or the one whose comment is being written.
- The age is counted from the later of the date in the file name and the modification date of the
  file, in periods of 24 hours.
- Only audio files of the configured folder whose name matches the pattern are considered.
- Selecting another folder or changing the file-name format turns it off.
- It runs on entering the app and once a day in the background (the system decides when). The app
  shows no notification; on the next entry a message says how many recordings were deleted
  automatically since the last one.

### View by contact

The top-bar icon switches between all the recordings and the list of callers, ordered by their
latest recording. *Settings → Initial view* chooses the one shown when the app opens (all the
recordings by default); the top-bar icon changes that setting too, so the app opens in the last
view chosen. Each caller looks like this:

```
Contact name            Photo
Numbers
3 recordings · 1 new        (the second part only if any is new)
Latest: date
```

- Without a contact, the number takes the first line and is not repeated.
- With the contacts permission, the recordings of a contact go together whatever the number.
  Otherwise, and for numbers without contact, the different formats of a number go together.
- Tapping a caller shows all its recordings, with the same actions, multiple selection, player and
  fast scroll as the full list. The back arrow or system back returns to the callers, which stay
  where they were.
- The button in the action bar of a recording of the full list also shows all the recordings of its
  contact or number. Going back then returns to the full list, where it was and with its search; the
  view shown when the app opens does not change.
- The search also works on the callers: those with any matching recording are shown, with all their
  recordings. It is hidden while a caller is open and kept on return.

## Initial setup

After installing the app:

- **Directory**: the default is `/sdcard/Recordings/CallRecordings`. Android requires the user to
  grant access through the system picker: in *Settings → Recordings folder*, tap *Select folder*.
  Without that access, the list shows a notice.
- **File-name format**: the default matches the current recorder, with names such as
  `CallRecord_20261216-181652_684523524.m4a`:
  - Pattern: `^CallRecord_(?<date>\d{8})-(?<time>\d{6})_(?<phone>.+)$`
  - Date format `yyyyMMdd` and time format `HHmmss`
- **Optional permissions**: contacts and call log. They can be granted from the notice in the list
  or from *Settings → Permissions*. The phone permission, for calling directly, is requested on the
  first call or granted there too.

## File-name parsing

Steps for each file:

1. Files whose MIME type is not `audio/*` are discarded.
2. The extension is removed: the regular expression is applied to the name without its extension.
3. The regular expression is searched for in the name, so it may match only part of it unless it
   is anchored with `^` and `$` (the default one is anchored). It must
   contain three named groups:
   - `date`: the date, parsed with the date format.
   - `time`: the time, parsed with the time format.
   - `phone`: the phone number, as it appears in the name.
4. The formats use `java.time.format.DateTimeFormatter` syntax (for example `yyyyMMdd`,
   `dd-MM-yyyy`, `HHmmss`, `HH.mm.ss`). They are parsed in strict mode, so impossible dates such as
   30 February are rejected. Date and time must be complete; precision is one second.
5. Files that do not match the pattern, or whose date or time cannot be parsed, are **not shown**.
   No warning is given.

The date and time in the name are local time, without a time zone. They are converted with the
device's current time zone.

The pattern is validated before it is saved: a valid expression, the required groups present and
valid formats.

### Adding new file-name formats

No code changes are needed, only knowledge of regular expressions. *Settings → File-name format*
has three fields, always visible:

- **Pattern**: a Java regular expression applied to the file name **without its extension**, with
  the named groups `(?<date>…)`, `(?<time>…)` and `(?<phone>…)`, each where that value appears in
  the name.
- **Date format** and **Time format**: the `java.time` patterns of the text captured by the `date`
  and `time` groups. The expression must match exactly that text.

Common formats and the part of the expression that matches them:

| Date format  | Regex                | Time format | Regex                |
|--------------|----------------------|-------------|----------------------|
| `yyyyMMdd`   | `\d{8}`              | `HHmmss`    | `\d{6}`              |
| `yyyy-MM-dd` | `\d{4}-\d{2}-\d{2}`  | `HH-mm-ss`  | `\d{2}-\d{2}-\d{2}`  |
| `ddMMyyyy`   | `\d{8}`              | `HH.mm.ss`  | `\d{2}\.\d{2}\.\d{2}` |
| `dd.MM.yyyy` | `\d{2}\.\d{2}\.\d{4}` | `HHmm`     | `\d{4}`              |

With a time format without seconds, a recording may not be matched with its call in the call log,
so the call type may be missing.

Below the fields, an **example of a valid file name** (with `.m4a`) is generated from the
expression and checked with the same parser that reads the files. If the pattern or a format has
errors, the message says so and the field shows the reason. No example is generated when the
formats do not fit the expression, or when it uses constructs the generator does not understand
(lookarounds, backreferences, inline flags, Unicode properties…); this does not prevent saving.

*Restore initial format* fills the three fields with the default values. Nothing is applied until
*Save* is tapped. The default and two expressions written by hand:

| Sample name (without extension)                | Regular expression                                                            | Date         | Time       |
|------------------------------------------------|-------------------------------------------------------------------------------|--------------|------------|
| `CallRecord_20261216-181652_684523524`         | `^CallRecord_(?<date>\d{8})-(?<time>\d{6})_(?<phone>.+)$`                     | `yyyyMMdd`   | `HHmmss`   |
| `684523524_16-12-2026_18.16.52`                | `^(?<phone>[+\d]+)_(?<date>\d{2}-\d{2}-\d{4})_(?<time>\d{2}\.\d{2}\.\d{2})$`  | `dd-MM-yyyy` | `HH.mm.ss` |
| `REC 20261216181652 from 684523524`            | `(?<date>\d{8})(?<time>\d{6}) from (?<phone>\d+)`                             | `yyyyMMdd`   | `HHmmss`   |

To change the **default** pattern (the one a fresh install gets), edit
`FileNamePatternConfig.DEFAULT` in
[domain/model/FileNamePatternConfig.kt](app/src/main/java/com/ryosoftware/call_recordings_manager/domain/model/FileNamePatternConfig.kt)
and add the corresponding case to the `FileNameParserTest` tests.

## Permissions and their limits

| Permission / access   | Used for                                              | If not granted |
|-----------------------|-------------------------------------------------------|----------------|
| SAF access to the directory | Listing, playing, sharing and deleting recordings | No recording is shown; a notice appears |
| `READ_CONTACTS`       | Contact name and photo (`PhoneLookup`)                | Only the number is shown, without photo |
| `READ_CALL_LOG`       | Call type (incoming/outgoing)                         | The call type is not shown |
| `CALL_PHONE`          | Calling from the action bar; requested on the first tap or from Settings | The dialer opens with the number |
| `RECEIVE_BOOT_COMPLETED` | Keeping the daily job of the automatic deletion after a restart | Granted on installation |

- The app does **not** request broad storage permissions (`READ_EXTERNAL_STORAGE`,
  `MANAGE_EXTERNAL_STORAGE`, `READ_MEDIA_AUDIO`). It only accesses the directory the user picks
  through SAF, and the granted access persists across restarts.
- When sharing, the document URI is sent with a temporary read grant for the receiving app.
- Only audio files inside the configured directory, whose name matches the current pattern, can
  be deleted.
- `READ_CALL_LOG` is restricted by Google Play policy. The app is not distributed through Google
  Play, so it is requested at runtime like any other dangerous permission. Publishing on Google
  Play would require declaring that permission and getting it approved.
- The permission notices in the list can be hidden; hiding is persistent. The status of the
  contacts, call log and phone permissions, and a button to grant them, remain available in
  *Settings → Permissions*. If the user has denied one of them permanently, the button opens the
  app's page in the system settings. `CALL_PHONE` has no notice in the list, and its card is only
  shown on devices that can make calls.
- Contact lookup uses the system `PhoneLookup`, which compares numbers according to the device
  region. A number saved with an international prefix may not match a file-name number without
  one if the device region is not the number's country.

## Search

The search field, always visible above the list, filters as the user types
([domain/search/RecordingSearch.kt](app/src/main/java/com/ryosoftware/call_recordings_manager/domain/search/RecordingSearch.kt)):

- **Name**: the text is looked for anywhere in the contact name, ignoring case, accents and
  repeated spaces (`marta sol` finds "Marta Soler Rovira").
- **Number**: when the text has only digits and separators (spaces, `+`, `-`, `.`, `/`,
  parentheses), its digits are looked for anywhere in the number's digits: `684 52` finds
  684523524. The country prefix gets no special treatment: `+34 684` finds +34684523524 but not
  684523524.
- **Comment**: like the name, the text is looked for anywhere in the recording's comment, ignoring
  case, accents and repeated spaces or line breaks. Text made only of digits is also looked for in
  comments.
- Only days with matches are shown, and each header counts only the matching recordings. When
  nothing matches, "No results" is shown.
- The search is not saved: after closing the app, the full list is shown again.

## Matching calls and recordings

Matching with the call log is **optional**: a valid recording is never hidden for lack of a
matching call. It is implemented in
[domain/matching/CallRecordingMatcher.kt](app/src/main/java/com/ryosoftware/call_recordings_manager/domain/matching/CallRecordingMatcher.kt).

1. **Candidate calls**: only incoming and outgoing calls count; missed, rejected, blocked, etc. do
   not. The call log is read from one day before the oldest recording to one day after the newest.
2. **Number**: the file-name number and the call-log number must match according to
   libphonenumber. The default region comes from the SIM; failing that, the network; failing that,
   the device locale.
   - Exact and national-number matches are accepted (`EXACT_MATCH`, `NSN_MATCH`), so numbers with
     and without the country prefix can be compared.
   - Partial matches (`SHORT_NSN_MATCH`) are rejected.
   - A number that cannot be parsed only matches identical digits.
3. **Time window**: the recording start must fall inside the call's window.
   - The window starts at the call start (inclusive).
   - It always includes the nominal end, `start + duration` (inclusive).
   - It is extended by up to 60 more seconds, because the call-log duration only counts talk time,
     not ringing time. The extension never reaches the start of the next incoming or outgoing call
     in the log, of any number; that start is excluded.
   - Calls with zero duration never get recordings.
   - Comparison is at one-second precision.
   - The 60 s tolerance is fixed (`END_TOLERANCE`).
4. **Time zone and DST**: the local time in the name is converted with the device time zone.
   - If the local time occurs twice (end of daylight saving time), both instants are tried.
   - If the local time does not exist (start of daylight saving time), the shift applied by
     `java.time` is used.
5. **Result**:
   - Exactly one candidate call: the recording is matched with it and the call type is shown.
   - No candidate call: the recording is shown without call data.
   - Several candidate calls: the recording is **ambiguous** and is shown without call data. A call
     is never assigned arbitrarily.

The audio duration plays no part in matching. It is read with `MediaMetadataRetriever` and stored
in a JSON cache keyed by file URI. An entry stays valid while the file keeps its size and
modification date.

## Running the tests

Gradle needs a JDK. The simplest option is the one bundled with Android Studio (JBR):

```bash
# Git Bash on Windows
export JAVA_HOME="/c/Program Files/Android/Android Studio/jbr"
```

```powershell
# PowerShell
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
```

| What                                              | Command                               |
|---------------------------------------------------|---------------------------------------|
| Build                                             | `./gradlew assembleDebug`             |
| Unit tests (JVM)                                  | `./gradlew testDebugUnitTest`         |
| Lint                                              | `./gradlew lintDebug`                 |
| Instrumented tests (connected device or emulator) | `./gradlew connectedDebugAndroidTest` |

In Android Studio you can also click the run icon next to a test class or folder. If it does not
appear, sync the project with Gradle.

**Unit tests** (`app/src/test`) cover the domain and the ViewModels with test doubles (`Fake*`):

- File-name parsing, validation and example generation; call matching, including DST and ambiguity; grouping; search.
- Use cases, including the safeguards of the automatic deletion; duration cache; DataStore; list
  and settings ViewModels.

**Instrumented tests** (`app/src/androidTest`):

- `Media3AudioPlayerTest`: real playback of a generated WAV, pause, seek, end and errors (missing
  file, unsupported format).
- `MediaMetadataDurationReaderTest`: reading real durations.
- `SafRecordingFileRepositoryTest`: behaviour without granted access and the deletion safeguards.
  It uses a directory the app has never been granted, so the result does not depend on earlier
  use of the app on the device.
- `RecordingItemTest`, `PlayerPanelTest`, `PermissionBannerTest`, `SearchFieldTest`,
  `FileNamePatternSectionTest`: Compose components, accessibility descriptions and actions. They set
  the language themselves (`testing/WithLocale.kt`), so they do not depend on the device language.
- `CommentDialogTest`, `AutoDeleteDialogTest`: the dialogs, with the texts of the device language.

Granting a directory through the system picker cannot be automated without interaction, so
reading real files through SAF has been verified manually.

> **Note:** `connectedDebugAndroidTest` uninstalls the app when it finishes, which erases its
> data: folder access, settings and granted permissions. Afterwards, select the folder again in
> the app.

## Certificate Signature Verification

The SHA-256 digest of the certificate used to sign the app is as follows, and remains constant regardless of the version:

`b28c6e07645ce96dd607011851fa02a84807b327d38ff8533289238e260619f0`

The app signature certification can be checked by the following command:

`apksigner verify --verbose --print-certs app-release.apk | grep "Signer #1 certificate SHA-256 digest"`

