<p align="center"><img src="docs/readme/banner.webp" alt="The Watcher: every film and series you watch, and what fits the time you have tonight." width="100%"></p>

<p align="center">
  <img alt="Android 8.0 or newer" src="https://img.shields.io/badge/Android-8.0%2B-3DDCBF?style=flat-square&labelColor=0D1413">
  <img alt="Kotlin 2.2" src="https://img.shields.io/badge/Kotlin-2.2-3DDCBF?style=flat-square&labelColor=0D1413">
  <img alt="Jetpack Compose" src="https://img.shields.io/badge/Jetpack-Compose-3DDCBF?style=flat-square&labelColor=0D1413">
  <img alt="Version 0.10.1" src="https://img.shields.io/badge/version-0.10.1-3DDCBF?style=flat-square&labelColor=0D1413">
  <img alt="No accounts, ads or trackers" src="https://img.shields.io/badge/accounts%2C_ads%2C_trackers-none-3DDCBF?style=flat-square&labelColor=0D1413">
</p>

**The Watcher** is an Android app for keeping track of films and series. It starts from a simple question: how long have you got? Your library stays on your phone, there is no account, and the APK is about 2.3 MB.

**[Download the latest APK](https://github.com/phanimapvs/the-watcher/releases/latest)**, open it on your phone and allow the install. You need Android 8.0 or newer and a free [TMDB API key](https://www.themoviedb.org/settings/api), pasted in Settings.

## Tonight

<img src="docs/readme/tonight.webp" alt="Home with a time slider and what fits in 1h 30m, a film page showing when to start to finish by midnight, and Ask your cinema suggesting what to watch tonight" width="100%">

- **Time first.** Home shows the episode or film that fits, and when it ends.
- **Cinema night and Pick for me** choose something by time, mood and genre.
- **Your week** plans evenings and marathons, with reminders.
- **Release radar** lists what is coming out.

## Track

<img src="docs/readme/track.webp" alt="A series page with a score for every episode, a slider across a 1,122 episode run, and a monthly calendar of what was watched" width="100%">

- **A score for every episode**, drawn as a chart.
- **Very long series** get one slider for the whole run, with the date you will finish.
- **Rewatches, moods and notes** go in your journal and timeline.
- **Spoilers stay hidden** until you tap.

## Explore

<img src="docs/readme/explore.webp" alt="A film series with progress and timeline, the To watch list sorted by length, and a map of favourite genres and directors" width="100%">

- **93 universes and film series** are built in. You can remove any of them or make your own.
- **Smart collections** fill themselves from rules, such as unseen thrillers under two hours.
- **Cinema DNA and yearbook** show what you really like, how sure that is, what you haven't explored yet and how your taste changes.
- **People** you follow, with their films and series.

## Ask your cinema

Type "What should I watch tonight?", "Which series haven't I finished?" or "rate Inception 9". The app reads this on the phone, answers from your library, and lets you undo changes.

For anything it can't read, you can add your own key for Claude, Gemini, OpenAI, Groq, OpenRouter or a compatible service. This is off until you turn it on. Only what is said in that chat is sent, never your library, history, scores, notes or TMDB key.

## Make it yours

<img src="docs/readme/themes.webp" alt="Home in all eight colour themes: teal, ember, gold, lime, ocean, violet, rose and silver" width="100%">

There are also two home screen widgets, full backups, and import from CSV files such as a Letterboxd diary.

## Build it

You need Android Studio and a free [TMDB API key](https://www.themoviedb.org/settings/api). Paste the key into the app's Settings, not into the code.

```sh
git clone https://github.com/phanimapvs/the-watcher.git
cd the-watcher
./gradlew assembleRelease        # app/build/outputs/apk/release
./gradlew testDebugUnitTest      # unit tests
```

To try it with made-up films, run `python tools/fake_tmdb.py`, install a build made with `./gradlew assembleDebug -Pfake` on an emulator, and type any word as the key.

**Built with** Kotlin, Jetpack Compose, Room, OkHttp and Coil.

## Credits

- This product uses the TMDB API but is not endorsed or certified by TMDB.
- Streaming availability comes from JustWatch.
- Built-in universes come from [Wikidata](https://www.wikidata.org).
- The typeface is [Figtree](https://github.com/erikdkennedy/figtree).

The screenshots use sample data and original artwork.
