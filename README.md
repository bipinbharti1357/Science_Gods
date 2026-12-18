# Indian Scientists & Gods

An Android app about 53 Indian scientists, with a separate section on 55 Indian gods and goddesses, in English, Gujarati
and Hindi. It features one scientist a day, with a
quote or fact, an audio story, offline downloads and daily reminders.

## Build

Open in Android Studio, or run `./gradlew :app:assembleDebug`. Tests: `./gradlew :app:testDebugUnitTest`.

## Content

Content is in `app/src/main/assets/`: scientists in `scientists.json`, gods and goddesses in `gods.json`. **Raise a file's
`version` whenever you edit it**, otherwise installed apps keep the old text. The two versions are independent. Keep each
`total` equal to the number of entries in that file, and do not use an `id` in both. `BundledContentTest` checks that every text exists in all three languages and scripts.

- **Categories** each belong to one section, set in `Category` in `domain/model/Scientist.kt`. `DEVA`, `DEVI`, `AVATAR`
  (of Vishnu), `SHIVA_AVATAR`, `DEVI_AVATAR`, `DURGA_FORM` (Navadurga) and `MAHAVIDYA` are in the gods section; all others are scientists. Only scientists can be the Scientist of the Day.
- **Order** in `gods.json` is the order on screen. Categories with `isOrdered` are also numbered, so put a new entry in its place.
- **Gods** use the same fields with another meaning: `birthplace` is a sacred place, `contribution` what they are known
  for, `biography` their story, `achievements` their symbols and `awards` their festivals. Leave `birthDate` empty.
- **Mantras and aartis** (gods only) are the same words in all three languages, written in that language's script; only
  a mantra's `title` and `meaning` are translated. On one page give every mantra a `title` or none. Check the wording against a published text and put its link in `aarti.sourceUrl`.
  Leave out `aarti` for a `SHIVA_AVATAR`, `DEVI_AVATAR`, `DURGA_FORM` or `MAHAVIDYA` that has none of its own.
- **Mantras for children** are in `baby_mantras.json`. It is read directly from the app, so it has no `version`.
- **The mantra collection** is in `mantras.json`, built from `mantras_hindi.md`: parts, groups and entries. An entry is a
  table row (`number`, `name`, `detail`, short `text`) or a longer mantra (`name` as its title, `text`, `meaning`). Like
  `baby_mantras.json` it has no `version`. `text` follows the mantra rule above; everything else is translated.
- **Quotes** go in `quotes` only if you have read the wording in the document at `sourceUrl`. If there is no such
  source, leave the list empty: the app then shows a fact. Gujarati and Hindi versions are labelled as translations.
- **Dates** are `YYYY-MM-DD`, or just a year when the day is unknown. Leave `birthDate` empty if even
  the century is uncertain. Leave out `deathDate` for living scientists.
- **Portraits** load from Wikimedia Commons, with the credit and source page shown on each profile. If there is no free portrait, leave
  all three image fields empty: the app shows the first letter of the name.

## Audio

There are no recordings yet. Until there are, the phone's text-to-speech engine narrates each story, which also works
offline. To use a recording, set its URL:

    "audio": { "en": "https://…/raman_en.mp3", "gu": null, "hi": null }

The server should send an `ETag` and support range requests, so paused downloads can continue.

### Mantras

On the mantra collection, the children's mantra screen and each god's page, every mantra can be heard: one at a
time, or all in turn, each 1, 3 or 11 times, with a pause between them. This is separate from the story player: a
mantra pauses any story, and a story stops any mantra. Mantras keep playing when you move to another screen, when the
app is in the background and when the screen is off. Inside the app, a mantra mini player above the navigation bar
shows the current mantra with previous, play/pause, next and close; tapping it opens the screen the mantras came from.
While there are mantras it takes the place of the story mini player. While mantras play, a notification and the lock screen show the
current mantra with play/pause, next and previous; headset buttons work too. Pausing stops the current mantra and
resuming starts it again, because the phone's voice cannot pause mid-word. After pausing, the screen offers Continue.

A mantra with a `recording` plays it. Without one, or if the recording cannot be played (for example offline and
never heard before), the phone's text-to-speech reads the Devanagari text with a Hindi voice at 0.75× speed.

To add a recording, give the mantra a `recording` in `mantras.json`, `baby_mantras.json` or `gods.json`. One
recording serves all three languages, because the words are the same:

    "recording": "https://…/gayatri.mp3"

or, to ship it inside the app so it works offline from the start, put the file in `app/src/main/assets/recordings/`:

    "recording": "asset:///recordings/gayatri.mp3"

MP3, M4A (AAC) and OGG all work. Streamed recordings are cached once heard (up to 100 MB), so they then play offline.
Bundled files make the app larger, so keep them short and compressed (mono, 64–96 kbps is plenty for chanting).
In `gods.json`, raise `version` as for any other edit. `BundledContentTest` checks that every bundled file exists and
that every other recording is an https link.

## Updating content without an app release

Host `scientists.json` and `gods.json` (same format, higher `version`) over HTTPS and build with the folder's URL:

    ./gradlew :app:assembleRelease -PcontentBaseUrl=https://example.com/content/

The app checks once a day. Without this property it never contacts a content server.

## Structure

| Package | Contents |
| --- | --- |
| `domain` | Models, repository interfaces, daily selection rules |
| `data` | Room, DataStore, Retrofit, downloads, narration |
| `playback` | Media3 service and the UI's controller for it |
| `reminders` | Alarms, receivers, notifications |
| `ui` | Compose screens and their view models |
