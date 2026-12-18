# Code Structure – Indian Scientists & Gods

Where everything is in the project and how the parts work together. For build steps and content rules, see
[README.md](README.md).

**Built with:** Kotlin, Jetpack Compose (Material 3), MVVM with Clean Architecture, Hilt, Room, DataStore, Retrofit,
Coil, Media3, AlarmManager and WorkManager. There is one Gradle module, `:app`.

## 1. Project folders

```text
IndianScientists/
├── build.gradle.kts               Plugins for the whole project
├── settings.gradle.kts            Module list and repositories
├── gradle.properties              Gradle settings
├── gradle/libs.versions.toml      Every library and its version
├── README.md                      Build steps and content rules
├── CODE_STRUCTURE.md              This file
└── app/
    ├── build.gradle.kts           App ID, SDK versions, dependencies
    ├── proguard-rules.pro         Rules for the shrunk release build
    ├── schemas/                   Room database schema, one file per version
    └── src/
        ├── main/
        │   ├── AndroidManifest.xml    Permissions, activity, service, receivers
        │   ├── assets/
        │   │   ├── scientists.json    53 scientists in three languages
        │   │   ├── gods.json          81 gods, goddesses and avatars in three languages
        │   │   ├── baby_mantras.json  Mantras for children in three languages
        │   │   ├── mantras.json       Mantra collection: 8 parts, 263 mantras, in three languages
        │   │   └── licenses/          Font licences
        │   ├── java/com/example/indianscientists/    Kotlin code (section 2)
        │   └── res/
        │       ├── values/            English text, colours, theme
        │       ├── values-gu/         Gujarati text
        │       ├── values-hi/         Hindi text
        │       ├── values-night/      Dark colours
        │       ├── font/              Hind (Hindi) and Hind Vadodara (Gujarati)
        │       ├── drawable/, mipmap-anydpi/    Launcher and notification icons
        │       └── xml/               Backup rules and supported languages
        └── test/                      Unit tests (section 6)
```

## 2. Kotlin code

```text
com/example/indianscientists/
├── IndianScientistsApp.kt         App start: alarms, daily worker, image loader
├── MainActivity.kt                The only activity: language, theme, notification taps
│
├── domain/                        Models and rules
│   ├── model/
│   │   ├── Scientist.kt           Scientist, AppLanguage, LocalizedText, quotes, sections, categories
│   │   ├── AudioDownload.kt       A download and its status
│   │   └── Settings.kt            UserSettings, theme, reminder time, alarm source
│   ├── repository/
│   │   └── Repositories.kt        Interfaces that the data layer implements
│   ├── DailySelector.kt           Chooses the Scientist of the Day; next alarm time
│   └── NarrationScript.kt         Builds the text that is read aloud
│
├── data/                          Where data comes from and is saved
│   ├── local/
│   │   ├── AppDatabase.kt         Room database, DAOs, converters
│   │   └── Entities.kt            Tables: scientists, favourites, daily picks, downloads
│   ├── remote/
│   │   └── ScientistApi.kt        Retrofit API and the JSON format
│   ├── repository/
│   │   ├── BabyMantraRepositoryImpl.kt   Reads baby_mantras.json
│   │   ├── MantraRepositoryImpl.kt       Reads mantras.json once and keeps it
│   │   ├── ScientistRepositoryImpl.kt    Loads scientists.json and gods.json into Room; favourites
│   │   └── DailyRepositoryImpl.kt        Saves one pick per day; history
│   ├── settings/
│   │   └── SettingsRepositoryImpl.kt     Settings in DataStore
│   ├── audio/
│   │   ├── AudioResolver.kt       Finds the audio to play for a story
│   │   ├── NarrationSynthesizer.kt       Text-to-speech to a WAV file
│   │   └── AudioFiles.kt          Audio file locations and cache size
│   ├── download/
│   │   ├── DownloadRepositoryImpl.kt     Start, pause, resume, delete
│   │   ├── DownloadWorker.kt      Saves one story in the background
│   │   └── HttpFileDownloader.kt  HTTP download that can continue after a pause
│   ├── ConnectivityObserver.kt    Online or offline
│   └── ContentSyncWorker.kt       Daily upkeep and content update
│
├── playback/                      Audio player
│   ├── MediaPlaybackService.kt    Media3 background playback and media notification
│   ├── PlayerController.kt        Connects the screens to the service
│   ├── PlaybackQueue.kt           Story IDs and the next/previous queue
│   ├── MantraVoice.kt             Plays mantras in turn, with repeats: the recording, or a Hindi voice
│   ├── MantraRecordings.kt        Plays and caches mantra recordings
│   └── MantraPlaybackService.kt   Media session for mantras: notification, lock screen, headset buttons
│
├── reminders/                     Daily notification and alarm
│   ├── AlarmScheduler.kt          Sets and cancels alarms
│   ├── Receivers.kt               Runs when an alarm fires; resets alarms after a reboot
│   └── NotificationHelper.kt      Notification channels and content
│
├── di/
│   └── AppModule.kt               Hilt: database, network, repositories
│
└── ui/                            Compose screens, with their view models
    ├── AppNavigation.kt           Routes, bottom tabs, mini player
    ├── Format.kt                  Date, time and duration text
    ├── theme/Theme.kt             Colours, fonts, light and dark
    ├── components/
    │   ├── Common.kt              Shared cards, rows, buttons, language selector
    │   └── Stamp.kt               Stamp-style portrait; first letter if no photo
    ├── onboarding/OnboardingScreen.kt    First-launch language choice
    ├── home/HomeScreen.kt         Home
    ├── explore/ExploreScreen.kt   Scientists or gods: list, search, categories
    ├── detail/DetailScreen.kt     Scientist profile
    ├── player/PlayerUi.kt         Mini player and full player
    ├── favorites/FavoritesScreen.kt      Favourites
    ├── downloads/DownloadsScreen.kt      Offline downloads
    ├── baby/BabyMantrasScreen.kt  Mantras for children
    ├── mantras/MantrasScreen.kt   Mantra collection: list of parts, and one part
    ├── mantras/MantraAudio.kt     Listen buttons, Listen to all and Repeat, shared with baby/ and detail/
    ├── mantras/MantraMiniPlayer.kt    Mini player for mantras, shown by AppNavigation
    ├── history/HistoryScreen.kt   Previous Scientists of the Day
    └── settings/SettingsScreen.kt Settings
```

## 3. How the layers connect

```text
ui (screen → view model)  ──►  domain (interfaces, models)  ◄──  data (Room, DataStore, network)
        │                                                          ▲
        └──►  playback (PlayerController → MediaPlaybackService) ──┘
```

- Screens get their state from a view model, and view models use the repository **interfaces** in `domain`.
- `data` implements those interfaces. `di/AppModule.kt` connects the two.
- `playback` and `reminders` use the same repositories, so they also work when the app is closed.

## 4. How the main features work

**Content:** `scientists.json` and `gods.json` → `ScientistRepositoryImpl` → Room → screens. Each file is loaded again only when its
`version` is higher than the stored one.

**Scientist of the Day:** `DailyRepositoryImpl` asks `DailySelector` for a scientist and saves the choice for that date.
Nobody repeats until everyone has had a turn.

**Playing audio:** Play button → `PlayerController` → `MediaPlaybackService` → `AudioResolver`, which tries in order:

1. the downloaded file
2. the recording on the server, if there is one and the phone is online
3. narration made on the phone by `NarrationSynthesizer`

**Daily reminders:** `AlarmScheduler` sets an alarm → `DailyAlarmReceiver` sets the next day's alarm, then shows the
knowledge notification or plays the audio. If Android does not allow automatic playback, a notification with a Play
button appears instead.

**Downloads:** `DownloadRepositoryImpl` → `DownloadWorker` → server file or narration → app storage. Progress is kept in
Room.

## 5. Where to make common changes

| To change | Edit |
| --- | --- |
| Add or edit a scientist | `assets/scientists.json`, then raise `version` and update `total` |
| Add or edit a god or goddess | `assets/gods.json`, then raise `version` and update `total` |
| Add or edit a mantra for children | `assets/baby_mantras.json` |
| Add or edit a mantra in the collection | `assets/mantras.json` |
| Add a mantra recording | `recording` on the mantra; bundled files in `assets/recordings/` (see README) |
| List a god in a second category | `alsoIn` in `assets/gods.json`, e.g. Hanuman has `["SHIVA_AVATAR"]` |
| Add a category | `Category` in `domain/model/Scientist.kt`, its label in `ui/components/Common.kt`, and all three `strings.xml` |
| Text on buttons and screens | `strings.xml` in `values`, `values-gu` **and** `values-hi` |
| Colours or fonts | `ui/theme/Theme.kt` |
| Order of the home sections | `ui/home/HomeScreen.kt` |
| Add a screen | New file in `ui/`, then a route in `ui/AppNavigation.kt` |
| Add a setting | `domain/model/Settings.kt`, `SettingsRepositoryImpl.kt`, `SettingsScreen.kt` |
| Narration voice, speed or pitch | `data/audio/NarrationSynthesizer.kt`, and change `_v2` in `AudioFiles.kt` so old audio is not reused |
| Notification text | `reminders/NotificationHelper.kt` and `strings.xml` |
| Database tables | `data/local/`, then raise the database version and add a migration |
| Library versions | `gradle/libs.versions.toml` |

## 6. Tests

In `app/src/test/java/com/example/indianscientists/`. Run them with `./gradlew :app:testDebugUnitTest`.

| File | Checks |
| --- | --- |
| `BundledContentTest.kt` | Every scientist has complete, valid content in all three languages |
| `DailyRepositoryTest.kt` | Gods are never the Scientist of the Day |
| `DailySelectorTest.kt` | Daily choice and next alarm time |
| `HttpFileDownloaderTest.kt` | Downloading, and continuing after a pause |
